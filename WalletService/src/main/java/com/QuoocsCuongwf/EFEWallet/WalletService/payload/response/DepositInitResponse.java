package com.QuoocsCuongwf.EFEWallet.WalletService.payload.response;

import com.QuoocsCuongwf.EFEWallet.WalletService.enums.PaymentProvider;
import com.QuoocsCuongwf.EFEWallet.WalletService.enums.TransactionStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DepositInitResponse {
    private UUID transactionId;
    private String orderId;
    private PaymentProvider provider;
    private BigDecimal amount;
    private TransactionStatus status;
    private String payUrl;
    private String message;
}
