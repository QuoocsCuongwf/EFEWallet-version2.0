package com.QuoocsCuongwf.EFEWallet.WalletService.entity;

import com.QuoocsCuongwf.EFEWallet.WalletService.Enum.WalletStatus;
import jakarta.persistence.*;
import lombok.*;
import lombok.extern.slf4j.Slf4j;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "wallet", indexes = {
        @Index(name = "idx_wallet_user_status", columnList = "userId,walletStatus")
})
@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class WalletEntity {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false, unique = true)
    private UUID userId;

    @Column(nullable = false, unique = true)
    private String walletAddress;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal balance;

    @Enumerated(EnumType.STRING)
    private WalletStatus walletStatus;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @Column(length = 500)
    private String lockedReason;

    private UUID lockedBy;

    private LocalDateTime lockedAt;
}
