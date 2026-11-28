package com.QuoocsCuongwf.EFEWallet.WalletService.Repository;

import com.QuoocsCuongwf.EFEWallet.WalletService.entity.WalletAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface WalletAuditLogRepository extends JpaRepository<WalletAuditLog, UUID> {
}
