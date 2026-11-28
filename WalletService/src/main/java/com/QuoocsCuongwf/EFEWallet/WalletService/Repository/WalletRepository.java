package com.QuoocsCuongwf.EFEWallet.WalletService.Repository;

import com.QuoocsCuongwf.EFEWallet.WalletService.Enum.WalletStatus;
import com.QuoocsCuongwf.EFEWallet.WalletService.entity.WalletEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WalletRepository extends JpaRepository<WalletEntity, UUID>,
        org.springframework.data.jpa.repository.JpaSpecificationExecutor<WalletEntity> {
    Boolean existsWalletEntitiesByUserId(UUID walletId,UUID userId);
    Optional<BigDecimal> getBalanceByUserId(UUID userId);
    Optional<WalletEntity> findByUserId(UUID userId);
    Optional<WalletEntity> findByWalletAddress(String walletAddress);
    boolean existsWalletEntityByUserId(UUID userId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
    SELECT w 
    FROM WalletEntity w 
    WHERE w.userId = :userId
      AND w.walletStatus = :status
""")
    Optional<WalletEntity> findByUserIdForUpdate(
            @Param("userId") UUID userId,
            @Param("status") WalletStatus status
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT w FROM WalletEntity w WHERE w.walletAddress = :walletAddress AND w.walletStatus = :status")
    Optional<WalletEntity> findByWalletAddressForUpdate(
            String walletAddress,
            WalletStatus status
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT w FROM WalletEntity w WHERE w.id IN :ids ORDER BY w.id")
    List<WalletEntity> findAllByIdInForUpdate(@Param("ids") Collection<UUID> ids);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT w FROM WalletEntity w WHERE w.id = :id")
    Optional<WalletEntity> findByIdForUpdate(@Param("id") UUID id);

    long countByWalletStatus(WalletStatus walletStatus);

    @Query("SELECT COALESCE(SUM(w.balance), 0) FROM WalletEntity w")
    BigDecimal sumBalances();

    @Query("SELECT COALESCE(SUM(w.balance), 0) FROM WalletEntity w WHERE w.walletStatus = :status")
    BigDecimal sumBalancesByWalletStatus(@Param("status") WalletStatus status);

    Page<WalletEntity> findAllByOrderByBalanceDesc(Pageable pageable);
}
