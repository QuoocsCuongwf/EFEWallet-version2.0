package com.QuoocsCuongwf.EFEWallet.WalletService.payload.request;

import com.QuoocsCuongwf.EFEWallet.WalletService.enums.PaymentProvider;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class DepositRequest {
    @NotNull(message = "Số tiền nạp không được để trống")
    @DecimalMin(value = "10000", message = "Số tiền nạp tối thiểu là 10.000 VND")
    @DecimalMax(value = "50000000", message = "Số tiền nạp tối đa là 50.000.000 VND")
    private BigDecimal amount;

    @NotNull(message = "Vui lòng chọn cổng thanh toán")
    private PaymentProvider provider;

    private String description;
}
