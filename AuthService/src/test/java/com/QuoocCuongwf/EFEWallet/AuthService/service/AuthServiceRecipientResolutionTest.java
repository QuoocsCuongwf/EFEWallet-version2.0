package com.QuoocCuongwf.EFEWallet.AuthService.service;

import com.QuoocCuongwf.EFEWallet.AuthService.entity.User;
import com.QuoocCuongwf.EFEWallet.AuthService.repository.RolesReponsitory;
import com.QuoocCuongwf.EFEWallet.AuthService.repository.UserReponsitory;
import com.QuoocCuongwf.EFEWallet.AuthService.security.JwtService;
import com.QuoocsCuongwf.EFEWallet.WalletService.grpc.LookupWalletReq;
import com.QuoocsCuongwf.EFEWallet.WalletService.grpc.LookupWalletRes;
import com.QuoocsCuongwf.EFEWallet.WalletService.grpc.WalletServiceGrpc;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthServiceRecipientResolutionTest {
    private final UserReponsitory userRepository = mock(UserReponsitory.class);
    private final WalletServiceGrpc.WalletServiceBlockingStub walletStub =
            mock(WalletServiceGrpc.WalletServiceBlockingStub.class);
    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(
                userRepository,
                mock(RolesReponsitory.class),
                mock(PasswordEncoder.class),
                mock(OtpService.class),
                mock(JwtService.class),
                mock(RedisTemplate.class)
        );
        ReflectionTestUtils.setField(authService, "walletStub", walletStub);
    }

    @Test
    void resolvesEmailToAnActiveWalletAddress() {
        UUID userId = UUID.randomUUID();
        when(userRepository.findUserByEmailIgnoreCase("recipient@example.com"))
                .thenReturn(Optional.of(User.builder().id(userId).enabled(true).build()));
        when(walletStub.lookupWallet(any(LookupWalletReq.class)))
                .thenReturn(LookupWalletRes.newBuilder()
                        .setFound(true)
                        .setWalletAddress("0x0123456789012345678901234567890123456789")
                        .build());

        assertEquals(
                "0x0123456789012345678901234567890123456789",
                authService.resolveRecipientWallet(" Recipient@Example.com ")
        );
        verify(walletStub).lookupWallet(LookupWalletReq.newBuilder().setUserId(userId.toString()).build());
    }

    @Test
    void resolvesWalletAddressWithoutLookingUpAnEmail() {
        String address = "0x0123456789012345678901234567890123456789";
        when(walletStub.lookupWallet(any(LookupWalletReq.class)))
                .thenReturn(LookupWalletRes.newBuilder().setFound(true).setWalletAddress(address).build());

        assertEquals(address, authService.resolveRecipientWallet(address.toUpperCase()));
        verify(userRepository, never()).findUserByEmailIgnoreCase(any());
        verify(walletStub).lookupWallet(LookupWalletReq.newBuilder().setWalletAddress(address).build());
    }

    @Test
    void returnsNotFoundForUnknownOrUnavailableRecipientWallet() {
        when(userRepository.findUserByEmailIgnoreCase("missing@example.com")).thenReturn(Optional.empty());

        ResponseStatusException unknownRecipient = assertThrows(
                ResponseStatusException.class,
                () -> authService.resolveRecipientWallet("missing@example.com")
        );
        assertEquals(HttpStatus.NOT_FOUND, unknownRecipient.getStatusCode());
        verify(walletStub, never()).lookupWallet(any(LookupWalletReq.class));

        UUID userId = UUID.randomUUID();
        when(userRepository.findUserByEmailIgnoreCase("no-wallet@example.com"))
                .thenReturn(Optional.of(User.builder().id(userId).enabled(true).build()));
        when(walletStub.lookupWallet(any(LookupWalletReq.class)))
                .thenReturn(LookupWalletRes.newBuilder().setFound(false).build());

        ResponseStatusException missingWallet = assertThrows(
                ResponseStatusException.class,
                () -> authService.resolveRecipientWallet("no-wallet@example.com")
        );
        assertEquals(HttpStatus.NOT_FOUND, missingWallet.getStatusCode());
    }
}
