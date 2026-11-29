package com.QuoocsCuongwf.EFEWallet.WalletService.service;

import com.QuoocsCuongwf.EFEWallet.WalletService.Enum.WalletStatus;
import com.QuoocsCuongwf.EFEWallet.WalletService.Repository.TransactionRepository;
import com.QuoocsCuongwf.EFEWallet.WalletService.Repository.WalletRepository;
import com.QuoocsCuongwf.EFEWallet.WalletService.config.PaymentProperties;
import com.QuoocsCuongwf.EFEWallet.WalletService.entity.TransactionEntity;
import com.QuoocsCuongwf.EFEWallet.WalletService.entity.WalletEntity;
import com.QuoocsCuongwf.EFEWallet.WalletService.enums.PaymentProvider;
import com.QuoocsCuongwf.EFEWallet.WalletService.enums.TransactionStatus;
import com.QuoocsCuongwf.EFEWallet.WalletService.enums.TransactionType;
import com.QuoocsCuongwf.EFEWallet.WalletService.exception.WalletNotFoundException;
import com.QuoocsCuongwf.EFEWallet.WalletService.payload.request.DepositRequest;
import com.QuoocsCuongwf.EFEWallet.WalletService.payload.response.DepositInitResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentDepositService {
    private static final UUID SYSTEM_USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000000");
    private static final DateTimeFormatter VNPAY_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final PaymentProperties paymentProperties;
    private final WalletRepository walletRepository;
    private final TransactionRepository transactionRepository;
    private final WalletService walletService;
    private final ObjectMapper objectMapper;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .build();

    @Transactional
    public DepositInitResponse initiateDeposit(UUID userId, DepositRequest request, String clientIp) {
        WalletEntity wallet = walletRepository.findByUserId(userId)
                .orElseThrow(() -> new WalletNotFoundException("Wallet for user " + userId + " not found"));
        if (wallet.getWalletStatus() != WalletStatus.ACTIVATE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ví đang bị khóa, không thể nạp tiền");
        }

        BigDecimal amount = request.getAmount().setScale(0, RoundingMode.HALF_UP);
        long amountLong = amount.longValueExact();
        String orderId = "DEP_" + request.getProvider().name() + "_" + System.currentTimeMillis() + "_"
                + UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT);
        String description = (request.getDescription() != null && !request.getDescription().isBlank())
                ? request.getDescription().trim()
                : "Nap tien vao vi EFEWallet qua " + request.getProvider().name();

        TransactionEntity tx = TransactionEntity.builder()
                .fromUserId(SYSTEM_USER_ID)
                .fromWallet("PAYMENT_" + request.getProvider().name())
                .toUserId(userId)
                .toWallet(wallet.getWalletAddress())
                .idempotencyKey(orderId)
                .externalTransactionId(orderId)
                .type(TransactionType.DEPOSIT)
                .status(TransactionStatus.PENDING)
                .amount(amount)
                .fee(BigDecimal.ZERO)
                .currency("VND")
                .description(description)
                .build();
        tx = transactionRepository.save(tx);

        String payUrl = switch (request.getProvider()) {
            case MOMO -> createMomoPayUrl(orderId, amountLong, description);
            case VNPAY -> createVnpayPayUrl(orderId, amountLong, description, clientIp);
            case STRIPE -> createStripePayUrl(orderId, amountLong, description);
        };

        return DepositInitResponse.builder()
                .transactionId(tx.getId())
                .orderId(orderId)
                .provider(request.getProvider())
                .amount(amount)
                .status(TransactionStatus.PENDING)
                .payUrl(payUrl)
                .message("Khởi tạo giao dịch nạp tiền thành công")
                .build();
    }

    private String createMomoPayUrl(String orderId, long amount, String orderInfo) {
        PaymentProperties.Momo momo = paymentProperties.getMomo();
        String requestId = orderId;
        String requestType = "payWithMethod";
        String extraData = "";
        String redirectUrl = appendQueryParam(paymentProperties.getReturnUrl(), "provider", "MOMO");
        String ipnUrl = (momo.getIpnUrl() != null && !momo.getIpnUrl().isBlank())
                ? momo.getIpnUrl()
                : paymentProperties.getBackendPublicUrl() + "/api/payments/webhook/momo";

        String rawSignature = "accessKey=" + momo.getAccessKey()
                + "&amount=" + amount
                + "&extraData=" + extraData
                + "&ipnUrl=" + ipnUrl
                + "&orderId=" + orderId
                + "&orderInfo=" + orderInfo
                + "&partnerCode=" + momo.getPartnerCode()
                + "&redirectUrl=" + redirectUrl
                + "&requestId=" + requestId
                + "&requestType=" + requestType;

        String signature = hmac("HmacSHA256", momo.getSecretKey(), rawSignature);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("partnerCode", momo.getPartnerCode());
        body.put("partnerName", "EFEWallet");
        body.put("storeId", "EFEWalletStore");
        body.put("requestId", requestId);
        body.put("amount", amount);
        body.put("orderId", orderId);
        body.put("orderInfo", orderInfo);
        body.put("redirectUrl", redirectUrl);
        body.put("ipnUrl", ipnUrl);
        body.put("lang", "vi");
        body.put("requestType", requestType);
        body.put("autoCapture", true);
        body.put("extraData", extraData);
        body.put("signature", signature);

        try {
            String json = objectMapper.writeValueAsString(body);
            HttpRequest httpRequest = HttpRequest.newBuilder()
                    .uri(URI.create(momo.getEndpoint()))
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofSeconds(20))
                    .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());
            JsonNode root = objectMapper.readTree(response.body());
            if (root.has("payUrl") && !root.get("payUrl").asText().isBlank()) {
                return root.get("payUrl").asText();
            }
            String errMsg = root.has("message") ? root.get("message").asText() : response.body();
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "MoMo error: " + errMsg);
        } catch (ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            log.error("Failed to create MoMo payment URL", e);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Không thể kết nối cổng MoMo: " + e.getMessage());
        }
    }

    private String createVnpayPayUrl(String orderId, long amount, String orderInfo, String clientIp) {
        PaymentProperties.Vnpay vnpay = paymentProperties.getVnpay();
        String returnUrl = (vnpay.getReturnUrl() != null && !vnpay.getReturnUrl().isBlank())
                ? vnpay.getReturnUrl()
                : paymentProperties.getReturnUrl();
        returnUrl = appendQueryParam(returnUrl, "provider", "VNPAY");

        ZonedDateTime now = ZonedDateTime.now(VN_ZONE);
        Map<String, String> params = new TreeMap<>();
        params.put("vnp_Version", "2.1.0");
        params.put("vnp_Command", "pay");
        params.put("vnp_TmnCode", vnpay.getTmnCode());
        params.put("vnp_Amount", String.valueOf(amount * 100L));
        params.put("vnp_CurrCode", "VND");
        params.put("vnp_TxnRef", orderId);
        params.put("vnp_OrderInfo", orderInfo);
        params.put("vnp_OrderType", "other");
        params.put("vnp_Locale", "vn");
        params.put("vnp_ReturnUrl", returnUrl);
        params.put("vnp_IpAddr", (clientIp == null || clientIp.isBlank() || clientIp.contains(":")) ? "127.0.0.1" : clientIp);
        params.put("vnp_CreateDate", VNPAY_FMT.format(now));
        params.put("vnp_ExpireDate", VNPAY_FMT.format(now.plusMinutes(15)));

        StringBuilder hashData = new StringBuilder();
        StringBuilder query = new StringBuilder();
        for (Map.Entry<String, String> entry : params.entrySet()) {
            if (entry.getValue() != null && !entry.getValue().isEmpty()) {
                if (!hashData.isEmpty()) {
                    hashData.append('&');
                    query.append('&');
                }
                String encodedKey = URLEncoder.encode(entry.getKey(), StandardCharsets.US_ASCII);
                String encodedVal = URLEncoder.encode(entry.getValue(), StandardCharsets.US_ASCII);
                hashData.append(entry.getKey()).append('=').append(encodedVal);
                query.append(encodedKey).append('=').append(encodedVal);
            }
        }
        String secureHash = hmac("HmacSHA512", vnpay.getHashSecret(), hashData.toString());
        return vnpay.getEndpoint() + "?" + query + "&vnp_SecureHash=" + secureHash;
    }

    private String createStripePayUrl(String orderId, long amount, String description) {
        PaymentProperties.Stripe stripe = paymentProperties.getStripe();
        if (stripe.getSecretKey() == null || stripe.getSecretKey().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Stripe secret key chưa được cấu hình");
        }
        String baseReturn = paymentProperties.getReturnUrl();
        String successUrl = appendQueryParam(
                appendQueryParam(baseReturn, "provider", "STRIPE"),
                "orderId", orderId
        ) + "&session_id={CHECKOUT_SESSION_ID}";
        String cancelUrl = appendQueryParam(
                appendQueryParam(
                        appendQueryParam(baseReturn, "provider", "STRIPE"),
                        "orderId", orderId
                ),
                "cancelled", "true"
        );

        Map<String, String> form = new LinkedHashMap<>();
        form.put("mode", "payment");
        form.put("client_reference_id", orderId);
        form.put("success_url", successUrl);
        form.put("cancel_url", cancelUrl);
        form.put("line_items[0][quantity]", "1");
        form.put("line_items[0][price_data][currency]", "vnd");
        form.put("line_items[0][price_data][unit_amount]", String.valueOf(amount));
        form.put("line_items[0][price_data][product_data][name]", "Nạp tiền ví EFEWallet");
        form.put("line_items[0][price_data][product_data][description]", description);
        form.put("metadata[orderId]", orderId);

        String encodedForm = encodeForm(form);
        try {
            HttpRequest httpRequest = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.stripe.com/v1/checkout/sessions"))
                    .header("Authorization", "Bearer " + stripe.getSecretKey())
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .timeout(Duration.ofSeconds(20))
                    .POST(HttpRequest.BodyPublishers.ofString(encodedForm, StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());
            JsonNode root = objectMapper.readTree(response.body());
            if (response.statusCode() >= 200 && response.statusCode() < 300 && root.has("url")) {
                return root.get("url").asText();
            }
            String errMsg = root.path("error").path("message").asText(response.body());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Stripe error: " + errMsg);
        } catch (ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            log.error("Failed to create Stripe Checkout session", e);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Không thể kết nối Stripe: " + e.getMessage());
        }
    }

    @Transactional
    public Map<String, Object> handleMomoCallback(Map<String, Object> payload) {
        String orderId = stringVal(payload.get("orderId"));
        String signature = stringVal(payload.get("signature"));
        PaymentProperties.Momo momo = paymentProperties.getMomo();

        String rawSignature = "accessKey=" + momo.getAccessKey()
                + "&amount=" + stringVal(payload.get("amount"))
                + "&extraData=" + stringVal(payload.get("extraData"))
                + "&message=" + stringVal(payload.get("message"))
                + "&orderId=" + orderId
                + "&orderInfo=" + stringVal(payload.get("orderInfo"))
                + "&orderType=" + stringVal(payload.get("orderType"))
                + "&partnerCode=" + stringVal(payload.get("partnerCode"))
                + "&payType=" + stringVal(payload.get("payType"))
                + "&requestId=" + stringVal(payload.get("requestId"))
                + "&responseTime=" + stringVal(payload.get("responseTime"))
                + "&resultCode=" + stringVal(payload.get("resultCode"))
                + "&transId=" + stringVal(payload.get("transId"));

        String expectedSig = hmac("HmacSHA256", momo.getSecretKey(), rawSignature);
        if (!expectedSig.equalsIgnoreCase(signature)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Chữ ký MoMo không hợp lệ");
        }

        boolean success = "0".equals(stringVal(payload.get("resultCode")));
        TransactionEntity tx = finalizeDeposit(orderId, success);
        return buildResultMap(tx, PaymentProvider.MOMO, success ? "Nạp tiền qua MoMo thành công" : "Giao dịch MoMo không thành công");
    }

    @Transactional
    public Map<String, Object> handleVnpayCallback(Map<String, String> params) {
        String receivedHash = params.getOrDefault("vnp_SecureHash", "");
        String orderId = params.getOrDefault("vnp_TxnRef", "");
        Map<String, String> sorted = new TreeMap<>();
        for (Map.Entry<String, String> entry : params.entrySet()) {
            String k = entry.getKey();
            if (k.startsWith("vnp_") && !k.equals("vnp_SecureHash") && !k.equals("vnp_SecureHashType")
                    && entry.getValue() != null && !entry.getValue().isEmpty()) {
                sorted.put(k, entry.getValue());
            }
        }
        StringBuilder hashData = new StringBuilder();
        for (Map.Entry<String, String> entry : sorted.entrySet()) {
            if (!hashData.isEmpty()) hashData.append('&');
            hashData.append(entry.getKey()).append('=')
                    .append(URLEncoder.encode(entry.getValue(), StandardCharsets.US_ASCII));
        }
        String expectedHash = hmac("HmacSHA512", paymentProperties.getVnpay().getHashSecret(), hashData.toString());
        if (!expectedHash.equalsIgnoreCase(receivedHash)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Chữ ký VNPay không hợp lệ");
        }

        boolean success = "00".equals(params.get("vnp_ResponseCode"))
                && (params.get("vnp_TransactionStatus") == null || "00".equals(params.get("vnp_TransactionStatus")));
        TransactionEntity tx = finalizeDeposit(orderId, success);
        return buildResultMap(tx, PaymentProvider.VNPAY, success ? "Nạp tiền qua VNPay thành công" : "Giao dịch VNPay không thành công");
    }

    @Transactional
    public Map<String, Object> handleStripeReturn(String orderId, String sessionId, boolean cancelled) {
        if (cancelled) {
            TransactionEntity tx = finalizeDeposit(orderId, false);
            return buildResultMap(tx, PaymentProvider.STRIPE, "Bạn đã hủy thanh toán Stripe");
        }
        if (sessionId == null || sessionId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Thiếu Stripe session_id");
        }
        try {
            HttpRequest httpRequest = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.stripe.com/v1/checkout/sessions/" + sessionId))
                    .header("Authorization", "Bearer " + paymentProperties.getStripe().getSecretKey())
                    .timeout(Duration.ofSeconds(15))
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());
            JsonNode root = objectMapper.readTree(response.body());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Không xác minh được phiên Stripe");
            }
            String paymentStatus = root.path("payment_status").asText("");
            String refOrderId = root.path("client_reference_id").asText(orderId);
            boolean success = "paid".equalsIgnoreCase(paymentStatus);
            TransactionEntity tx = finalizeDeposit(refOrderId, success);
            return buildResultMap(tx, PaymentProvider.STRIPE, success ? "Nạp tiền qua Stripe thành công" : "Thanh toán Stripe chưa hoàn tất");
        } catch (ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            log.error("Failed to verify Stripe session", e);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Lỗi xác minh Stripe: " + e.getMessage());
        }
    }

    @Transactional
    public Map<String, Object> handleStripeWebhook(String rawPayload, String sigHeader) {
        String webhookSecret = paymentProperties.getStripe().getWebhookSecret();
        if (webhookSecret != null && !webhookSecret.isBlank() && !webhookSecret.contains("your_webhook_secret")) {
            verifyStripeSignature(rawPayload, sigHeader, webhookSecret);
        }
        try {
            JsonNode root = objectMapper.readTree(rawPayload);
            String eventType = root.path("type").asText("");
            if ("checkout.session.completed".equals(eventType)) {
                JsonNode session = root.path("data").path("object");
                String orderId = session.path("client_reference_id").asText(session.path("metadata").path("orderId").asText(""));
                boolean paid = "paid".equalsIgnoreCase(session.path("payment_status").asText(""));
                if (!orderId.isBlank()) {
                    finalizeDeposit(orderId, paid);
                }
            }
            return Map.of("received", true);
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid Stripe webhook payload");
        }
    }

    private TransactionEntity finalizeDeposit(String orderId, boolean success) {
        TransactionEntity tx = transactionRepository.findByExternalTransactionIdForUpdate(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy giao dịch nạp tiền: " + orderId));
        if (tx.getStatus() == TransactionStatus.SUCCESS || tx.getStatus() == TransactionStatus.FAILED) {
            return tx; // Idempotent: already processed
        }
        if (success) {
            walletService.credit(tx.getAmount(), tx.getToWallet());
            tx.setStatus(TransactionStatus.SUCCESS);
        } else {
            tx.setStatus(TransactionStatus.FAILED);
        }
        return transactionRepository.save(tx);
    }

    private Map<String, Object> buildResultMap(TransactionEntity tx, PaymentProvider provider, String message) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("transactionId", tx.getId());
        map.put("orderId", tx.getExternalTransactionId());
        map.put("provider", provider.name());
        map.put("amount", tx.getAmount());
        map.put("status", tx.getStatus().name());
        map.put("success", tx.getStatus() == TransactionStatus.SUCCESS);
        map.put("message", message);
        return map;
    }

    private void verifyStripeSignature(String payload, String sigHeader, String secret) {
        if (sigHeader == null || sigHeader.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing Stripe-Signature header");
        }
        String timestamp = null;
        String v1 = null;
        for (String part : sigHeader.split(",")) {
            String[] kv = part.split("=", 2);
            if (kv.length == 2) {
                if ("t".equals(kv[0].trim())) timestamp = kv[1].trim();
                if ("v1".equals(kv[0].trim())) v1 = kv[1].trim();
            }
        }
        if (timestamp == null || v1 == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid Stripe-Signature format");
        }
        String expected = hmac("HmacSHA256", secret, timestamp + "." + payload);
        if (!expected.equalsIgnoreCase(v1)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid Stripe webhook signature");
        }
    }

    private static String hmac(String algorithm, String key, String data) {
        try {
            Mac mac = Mac.getInstance(algorithm);
            mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), algorithm));
            byte[] bytes = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                sb.append(String.format("%02x", b & 0xff));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("HMAC calculation failed", e);
        }
    }

    private static String encodeForm(Map<String, String> form) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : form.entrySet()) {
            if (!sb.isEmpty()) sb.append('&');
            sb.append(URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8))
                    .append('=')
                    .append(URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8));
        }
        return sb.toString();
    }

    private static String appendQueryParam(String url, String key, String value) {
        String sep = url.contains("?") ? "&" : "?";
        return url + sep + URLEncoder.encode(key, StandardCharsets.UTF_8) + "=" + URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String stringVal(Object obj) {
        return obj == null ? "" : String.valueOf(obj);
    }
}
