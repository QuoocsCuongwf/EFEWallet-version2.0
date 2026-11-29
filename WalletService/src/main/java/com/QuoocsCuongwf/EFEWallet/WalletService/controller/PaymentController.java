package com.QuoocsCuongwf.EFEWallet.WalletService.controller;

import com.QuoocsCuongwf.EFEWallet.WalletService.payload.request.DepositRequest;
import com.QuoocsCuongwf.EFEWallet.WalletService.payload.response.ApiResponse;
import com.QuoocsCuongwf.EFEWallet.WalletService.payload.response.DepositInitResponse;
import com.QuoocsCuongwf.EFEWallet.WalletService.service.PaymentDepositService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class PaymentController {
    private final PaymentDepositService paymentDepositService;

    @PostMapping("/api/v1/wallet/deposit")
    public ResponseEntity<ApiResponse<DepositInitResponse>> initiateDeposit(
            Authentication auth,
            @Valid @RequestBody DepositRequest request,
            HttpServletRequest httpRequest
    ) {
        UUID userId = UUID.fromString(auth.getName());
        String clientIp = extractClientIp(httpRequest);
        return ResponseEntity.ok(ApiResponse.success(
                paymentDepositService.initiateDeposit(userId, request, clientIp)
        ));
    }

    @PostMapping("/api/payments/webhook/momo")
    public ResponseEntity<Map<String, Object>> momoWebhook(@RequestBody Map<String, Object> payload) {
        return ResponseEntity.ok(paymentDepositService.handleMomoCallback(payload));
    }

    @GetMapping("/api/payments/webhook/vnpay")
    public ResponseEntity<Map<String, Object>> vnpayWebhook(@RequestParam Map<String, String> params) {
        return ResponseEntity.ok(paymentDepositService.handleVnpayCallback(params));
    }

    @PostMapping("/api/payments/webhook/stripe")
    public ResponseEntity<Map<String, Object>> stripeWebhook(
            @RequestBody String rawPayload,
            @RequestHeader(value = "Stripe-Signature", required = false) String sigHeader
    ) {
        return ResponseEntity.ok(paymentDepositService.handleStripeWebhook(rawPayload, sigHeader));
    }

    @GetMapping("/api/payments/verify")
    public ResponseEntity<ApiResponse<Map<String, Object>>> verifyReturn(
            @RequestParam Map<String, String> params
    ) {
        String provider = params.getOrDefault("provider", "").toUpperCase();
        Map<String, Object> result;
        if ("VNPAY".equals(provider) || params.containsKey("vnp_TxnRef")) {
            result = paymentDepositService.handleVnpayCallback(params);
        } else if ("MOMO".equals(provider) || params.containsKey("partnerCode")) {
            Map<String, Object> objParams = new LinkedHashMap<>(params);
            result = paymentDepositService.handleMomoCallback(objParams);
        } else if ("STRIPE".equals(provider) || params.containsKey("session_id")) {
            boolean cancelled = "true".equalsIgnoreCase(params.get("cancelled"));
            result = paymentDepositService.handleStripeReturn(
                    params.getOrDefault("orderId", ""),
                    params.get("session_id"),
                    cancelled
            );
        } else {
            return ResponseEntity.badRequest().body(
                    ApiResponse.<Map<String, Object>>builder()
                            .success(false)
                            .message("Không xác định được cổng thanh toán")
                            .build()
            );
        }
        return ResponseEntity.ok(ApiResponse.success(result));
    }

    private String extractClientIp(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            return xff.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
