package com.QuoocCuongwf.EFEWallet.AuthService.payload.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RecipientResolutionRequest(
        @NotBlank
        @Size(max = 254)
        String recipient
) {
}
