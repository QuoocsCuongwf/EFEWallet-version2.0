package com.QuoocCuongwf.EFEWallet.AuthService.service;

import com.QuoocCuongwf.EFEWallet.AuthService.entity.AdminAuditLog;
import com.QuoocCuongwf.EFEWallet.AuthService.repository.AdminAuditLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AdminAuditService {
    private final AdminAuditLogRepository repository;
    private final ObjectMapper objectMapper;

    @Transactional
    public void record(UUID actorId, String action, String targetType, String targetId,
                       String reason, Object beforeState, Object afterState, String ipAddress) {
        AdminAuditLog log = new AdminAuditLog();
        log.setAdminUserId(actorId);
        log.setAction(action);
        log.setTargetType(targetType);
        log.setTargetId(targetId);
        log.setReason(reason);
        log.setBeforeState(toJson(beforeState));
        log.setAfterState(toJson(afterState));
        log.setIpAddress(ipAddress);
        repository.save(log);
    }

    @Transactional(readOnly = true)
    public Page<AdminAuditLog> findLogs(Pageable pageable) {
        return repository.findAll(pageable);
    }

    private String toJson(Object state) {
        if (state == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(state);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Could not serialize audit state", exception);
        }
    }
}
