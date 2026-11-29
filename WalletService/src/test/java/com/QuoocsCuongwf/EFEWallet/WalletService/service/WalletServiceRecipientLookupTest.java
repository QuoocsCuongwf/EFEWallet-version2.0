package com.QuoocsCuongwf.EFEWallet.WalletService.service;

import com.QuoocsCuongwf.EFEWallet.WalletService.Enum.WalletStatus;
import com.QuoocsCuongwf.EFEWallet.WalletService.Repository.WalletRepository;
import com.QuoocsCuongwf.EFEWallet.WalletService.entity.WalletEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class WalletServiceRecipientLookupTest {
    private final WalletRepository walletRepository = mock(WalletRepository.class);
    private WalletService walletService;

    @BeforeEach
    void setUp() {
        walletService = new WalletService(walletRepository, mock(RedisTemplate.class));
    }

    @Test
    void returnsAddressOnlyForActiveWallets() {
        UUID userId = UUID.randomUUID();
        String address = "0x0123456789012345678901234567890123456789";
        WalletEntity activeWallet = WalletEntity.builder()
                .walletAddress(address)
                .walletStatus(WalletStatus.ACTIVATE)
                .build();
        WalletEntity lockedWallet = WalletEntity.builder()
                .walletAddress(address)
                .walletStatus(WalletStatus.LOCKED)
                .build();
        when(walletRepository.findByUserId(userId)).thenReturn(Optional.of(activeWallet));
        when(walletRepository.findByWalletAddress(address)).thenReturn(Optional.of(lockedWallet));

        assertEquals(Optional.of(address), walletService.findActiveWalletAddressByUserId(userId));
        assertTrue(walletService.findActiveWalletAddressByAddress(address).isEmpty());
    }
}
