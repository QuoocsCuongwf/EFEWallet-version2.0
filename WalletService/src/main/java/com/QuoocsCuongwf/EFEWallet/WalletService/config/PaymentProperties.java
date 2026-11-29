package com.QuoocsCuongwf.EFEWallet.WalletService.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "app.payment")
public class PaymentProperties {
    private String frontendUrl = "http://localhost:3000";
    private String returnUrl = "http://localhost:3000/checkout/result";
    private String backendPublicUrl = "http://localhost:8080";

    private Momo momo = new Momo();
    private Vnpay vnpay = new Vnpay();
    private Stripe stripe = new Stripe();

    @Data
    public static class Momo {
        private String endpoint = "https://test-payment.momo.vn/v2/gateway/api/create";
        private String partnerCode = "MOMO";
        private String accessKey = "";
        private String secretKey = "";
        private String ipnUrl = "";
    }

    @Data
    public static class Vnpay {
        private String endpoint = "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html";
        private String tmnCode = "";
        private String hashSecret = "";
        private String returnUrl = "";
    }

    @Data
    public static class Stripe {
        private String publishableKey = "";
        private String secretKey = "";
        private String webhookSecret = "";
    }
}
