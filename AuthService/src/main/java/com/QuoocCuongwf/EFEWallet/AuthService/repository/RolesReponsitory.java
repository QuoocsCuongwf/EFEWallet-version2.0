package com.QuoocCuongwf.EFEWallet.AuthService.repository;

import com.QuoocCuongwf.EFEWallet.AuthService.entity.Roles;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface RolesReponsitory extends JpaRepository<Roles, UUID> {
    public Optional<Roles> findRolesByName(String name);
    public Optional<Roles> findRolesById(UUID id);
    boolean existsByNameIgnoreCase(String name);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Roles r WHERE UPPER(r.name) = UPPER(:name)")
    Optional<Roles> findByNameForUpdate(@Param("name") String name);
}
