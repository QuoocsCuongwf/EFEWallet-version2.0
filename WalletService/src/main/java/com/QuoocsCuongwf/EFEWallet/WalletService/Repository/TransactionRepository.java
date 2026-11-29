package com.QuoocsCuongwf.EFEWallet.WalletService.Repository;

import com.QuoocsCuongwf.EFEWallet.WalletService.entity.TransactionEntity;
import com.QuoocsCuongwf.EFEWallet.WalletService.enums.TransactionStatus;
import com.QuoocsCuongwf.EFEWallet.WalletService.enums.TransactionType;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.List;
import java.util.UUID;
import java.time.LocalDateTime;

public interface TransactionRepository extends JpaRepository<TransactionEntity, UUID>,
        JpaSpecificationExecutor<TransactionEntity> {

    @Query("""
            SELECT t FROM TransactionEntity t
            WHERE (t.fromUserId = :userId OR t.toUserId = :userId)
              AND (:status IS NULL OR t.status = :status)
              AND (:type IS NULL OR t.type = :type)
            """)
    Page<TransactionEntity> findHistoryByUserId(
            @Param("userId") UUID userId,
            @Param("status") TransactionStatus status,
            @Param("type") TransactionType type,
            Pageable pageable
    );

    @Query("""
            SELECT t FROM TransactionEntity t
            WHERE t.id = :id
              AND (t.fromUserId = :userId OR t.toUserId = :userId)
            """)
    Optional<TransactionEntity> findByIdAndUserId(
            @Param("id") UUID id,
            @Param("userId") UUID userId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM TransactionEntity t WHERE t.id = :id")
    Optional<TransactionEntity> findByIdForUpdate(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM TransactionEntity t WHERE t.externalTransactionId = :externalId")
    Optional<TransactionEntity> findByExternalTransactionIdForUpdate(@Param("externalId") String externalId);

    long countByStatus(TransactionStatus status);

    long countByType(TransactionType type);

    @Query("""
            SELECT t.type, t.status, COUNT(t), COALESCE(SUM(t.amount), 0)
            FROM TransactionEntity t
            WHERE t.createdAt >= :from
            GROUP BY t.type, t.status
            ORDER BY t.type, t.status
            """)
    List<Object[]> summarizeByTypeAndStatusSince(@Param("from") LocalDateTime from);
}
