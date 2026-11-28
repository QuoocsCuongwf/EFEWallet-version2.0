package com.QuoocCuongwf.EFEWallet.AuthService.repository;

import com.QuoocCuongwf.EFEWallet.AuthService.entity.AdminAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface AdminAuditLogRepository extends JpaRepository<AdminAuditLog, UUID> {
}
