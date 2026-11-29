package com.QuoocCuongwf.EFEWallet.AuthService.repository;

import com.QuoocCuongwf.EFEWallet.AuthService.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface UserReponsitory extends JpaRepository<User, UUID>, JpaSpecificationExecutor<User> {
     public Optional<User> findUserByEmail(String email);
     Optional<User> findUserByEmailIgnoreCase(String email);

     boolean existsByEmail(String email);
     @Override
     Optional<User> findById(UUID uuid);

     long countByEnabled(boolean enabled);

     long countByCreatedAtAfter(java.time.LocalDateTime createdAt);

     @Query("SELECT COUNT(DISTINCT u) FROM User u JOIN u.role r WHERE r.id = :roleId")
     long countUsersWithRole(@Param("roleId") UUID roleId);

     @Query("SELECT COUNT(DISTINCT u) FROM User u JOIN u.role r WHERE r.id = :roleId AND u.enabled = true")
     long countEnabledUsersWithRole(@Param("roleId") UUID roleId);
}
