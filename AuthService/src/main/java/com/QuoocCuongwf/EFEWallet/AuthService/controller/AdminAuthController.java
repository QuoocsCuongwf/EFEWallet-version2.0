package com.QuoocCuongwf.EFEWallet.AuthService.controller;

import com.QuoocCuongwf.EFEWallet.AuthService.entity.AdminAuditLog;
import com.QuoocCuongwf.EFEWallet.AuthService.entity.Permissions;
import com.QuoocCuongwf.EFEWallet.AuthService.entity.Roles;
import com.QuoocCuongwf.EFEWallet.AuthService.entity.User;
import com.QuoocCuongwf.EFEWallet.AuthService.repository.PermissionsRepository;
import com.QuoocCuongwf.EFEWallet.AuthService.repository.RolesReponsitory;
import com.QuoocCuongwf.EFEWallet.AuthService.repository.UserReponsitory;
import com.QuoocCuongwf.EFEWallet.AuthService.security.JwtService;
import com.QuoocCuongwf.EFEWallet.AuthService.service.AdminAuditService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/admin/auth")
@RequiredArgsConstructor
public class AdminAuthController {
    private static final String SYSTEM_ROLE_USER = "USER";
    private static final String SYSTEM_ROLE_ADMIN = "ADMIN";
    private static final String DISABLED_USER_PREFIX = "auth:user-disabled:";

    private final UserReponsitory userRepository;
    private final RolesReponsitory rolesRepository;
    private final PermissionsRepository permissionsRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RedisTemplate<Object, Object> redisTemplate;
    private final AdminAuditService auditService;

    @GetMapping("/stats")
    @PreAuthorize("hasAuthority('ADMIN_MANAGE_USERS')")
    public UserStats stats() {
        LocalDateTime now = LocalDateTime.now();
        return new UserStats(
                userRepository.count(),
                userRepository.countByEnabled(true),
                userRepository.countByEnabled(false),
                userRepository.countByCreatedAtAfter(now.minusDays(7)),
                userRepository.countByCreatedAtAfter(now.minusDays(30))
        );
    }

    @GetMapping("/users")
    @PreAuthorize("hasAuthority('ADMIN_MANAGE_USERS')")
    public PageResult<UserView> users(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Boolean enabled,
            @RequestParam(required = false) String role,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Pageable pageable = pageRequest(page, size);
        Specification<User> specification = (root, query, criteriaBuilder) -> {
            var predicates = new java.util.ArrayList<jakarta.persistence.criteria.Predicate>();
            if (keyword != null && !keyword.isBlank()) {
                String pattern = "%" + keyword.trim().toLowerCase() + "%";
                predicates.add(criteriaBuilder.or(
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("email")), pattern),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("firstName")), pattern),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("lastName")), pattern)
                ));
            }
            if (enabled != null) {
                predicates.add(criteriaBuilder.equal(root.get("enabled"), enabled));
            }
            if (role != null && !role.isBlank()) {
                var roleJoin = root.join("role", jakarta.persistence.criteria.JoinType.LEFT);
                predicates.add(criteriaBuilder.equal(criteriaBuilder.upper(roleJoin.get("name")),
                        role.trim().toUpperCase(Locale.ROOT)));
                query.distinct(true);
            }
            return criteriaBuilder.and(predicates.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
        return PageResult.from(userRepository.findAll(specification, pageable).map(this::toUserView));
    }

    @GetMapping("/users/{id}")
    @PreAuthorize("hasAuthority('ADMIN_MANAGE_USERS')")
    public UserView user(@PathVariable UUID id) {
        return toUserView(findUser(id));
    }

    @PostMapping("/users")
    @PreAuthorize("hasAuthority('ADMIN_MANAGE_USERS')")
    @Transactional
    public UserView createUser(@Valid @RequestBody CreateUserRequest request, HttpServletRequest httpRequest) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmail(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already in use");
        }
        Set<Roles> roles = resolveRoles(request.roleIds());
        User user = User.builder()
                .email(email)
                .password(passwordEncoder.encode(request.password()))
                .firstName(request.firstName().trim())
                .lastName(request.lastName().trim())
                .enabled(true)
                .role(roles)
                .build();
        user = userRepository.save(user);
        auditService.record(actorId(), "USER_CREATE", "USER", user.getId().toString(),
                request.reason(), null, toUserView(user), clientIp(httpRequest));
        return toUserView(user);
    }

    @PatchMapping("/users/{id}/status")
    @PreAuthorize("hasAuthority('ADMIN_MANAGE_USERS')")
    @Transactional
    public UserView setUserStatus(@PathVariable UUID id, @Valid @RequestBody UserStatusRequest request,
                                  HttpServletRequest httpRequest) {
        User actor = jwtService.getCurrrentUser();
        User user = findUser(id);
        if (!request.enabled() && actor.getId().equals(user.getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Administrators cannot disable their own account");
        }
        boolean previous = user.isEnabled();
        if (previous && !request.enabled() && hasRole(user, SYSTEM_ROLE_ADMIN)) {
            Roles adminRole = rolesRepository.findByNameForUpdate(SYSTEM_ROLE_ADMIN)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "ADMIN role is not configured"));
            if (userRepository.countEnabledUsersWithRole(adminRole.getId()) <= 1) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Cannot disable the last active administrator");
            }
        }
        user.setEnabled(request.enabled());
        user = userRepository.save(user);
        revokeSessionsAfterCommit(id, request.enabled());
        UserView after = toUserView(user);
        auditService.record(actor.getId(), request.enabled() ? "USER_UNLOCK" : "USER_LOCK", "USER",
                id.toString(), request.reason(), java.util.Map.of("enabled", previous),
                java.util.Map.of("enabled", request.enabled()), clientIp(httpRequest));
        return after;
    }

    @PutMapping("/users/{id}/roles")
    @PreAuthorize("hasAuthority('ADMIN_MANAGE_USERS')")
    @Transactional
    public UserView setUserRoles(@PathVariable UUID id, @Valid @RequestBody UserRolesRequest request,
                                 HttpServletRequest httpRequest) {
        User actor = jwtService.getCurrrentUser();
        User target = findUser(id);
        boolean wasAdmin = hasRole(target, SYSTEM_ROLE_ADMIN);
        Set<Roles> roles = resolveRoles(request.roleIds());
        boolean willBeAdmin = roles.stream().anyMatch(role -> SYSTEM_ROLE_ADMIN.equalsIgnoreCase(role.getName()));
        Roles adminRole = rolesRepository.findByNameForUpdate(SYSTEM_ROLE_ADMIN)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "ADMIN role is not configured"));
        if (actor.getId().equals(target.getId()) && wasAdmin && !willBeAdmin) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Administrators cannot remove their own ADMIN role");
        }
        if (wasAdmin && !willBeAdmin) {
            if (userRepository.countUsersWithRole(adminRole.getId()) <= 1) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Cannot remove the last administrator");
            }
            if (target.isEnabled() && userRepository.countEnabledUsersWithRole(adminRole.getId()) <= 1) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Cannot remove the last active administrator");
            }
        }
        Set<String> before = roleNames(target);
        target.setRole(roles);
        target = userRepository.save(target);
        UserView after = toUserView(target);
        auditService.record(actor.getId(), "USER_ROLES_UPDATE", "USER", id.toString(),
                request.reason(), before, roleNames(target), clientIp(httpRequest));
        return after;
    }

    @GetMapping("/roles")
    @PreAuthorize("hasAuthority('ADMIN_MANAGE_ROLES')")
    @Transactional(readOnly = true)
    public List<RoleView> roles() {
        return rolesRepository.findAll(Sort.by("name")).stream().map(this::toRoleView).toList();
    }

    @PostMapping("/roles")
    @PreAuthorize("hasAuthority('ADMIN_MANAGE_ROLES')")
    @Transactional
    public RoleView createRole(@Valid @RequestBody RoleRequest request, HttpServletRequest httpRequest) {
        String name = request.name().trim().toUpperCase(Locale.ROOT);
        if (rolesRepository.existsByNameIgnoreCase(name)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Role already exists");
        }
        Roles role = new Roles();
        role.setId(UUID.randomUUID());
        role.setName(name);
        role.setPermissions(resolvePermissions(request.permissionIds()));
        role = rolesRepository.save(role);
        RoleView view = toRoleView(role);
        auditService.record(actorId(), "ROLE_CREATE", "ROLE", role.getId().toString(),
                request.reason(), null, view, clientIp(httpRequest));
        return view;
    }

    @PutMapping("/roles/{id}")
    @PreAuthorize("hasAuthority('ADMIN_MANAGE_ROLES')")
    @Transactional
    public RoleView updateRole(@PathVariable UUID id, @Valid @RequestBody RoleRequest request,
                               HttpServletRequest httpRequest) {
        Roles role = findRole(id);
        String currentName = role.getName();
        String updatedName = request.name().trim().toUpperCase(Locale.ROOT);
        if (isSystemRole(currentName) && !currentName.equals(updatedName)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "System roles cannot be renamed");
        }
        if (!currentName.equals(updatedName) && rolesRepository.existsByNameIgnoreCase(updatedName)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Role already exists");
        }
        RoleView before = toRoleView(role);
        role.setName(updatedName);
        role.setPermissions(resolvePermissions(request.permissionIds()));
        role = rolesRepository.save(role);
        RoleView after = toRoleView(role);
        auditService.record(actorId(), "ROLE_UPDATE", "ROLE", id.toString(),
                request.reason(), before, after, clientIp(httpRequest));
        return after;
    }

    @DeleteMapping("/roles/{id}")
    @PreAuthorize("hasAuthority('ADMIN_MANAGE_ROLES')")
    @Transactional
    public void deleteRole(@PathVariable UUID id, HttpServletRequest httpRequest) {
        Roles role = findRole(id);
        if (isSystemRole(role.getName())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "System roles cannot be deleted");
        }
        if (userRepository.countUsersWithRole(role.getId()) > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Reassign users before deleting a role");
        }
        RoleView before = toRoleView(role);
        role.setPermissions(Set.of());
        rolesRepository.save(role);
        rolesRepository.delete(role);
        auditService.record(actorId(), "ROLE_DELETE", "ROLE", id.toString(),
                "Role deleted", before, null, clientIp(httpRequest));
    }

    @GetMapping("/permissions")
    @PreAuthorize("hasAuthority('ADMIN_MANAGE_PERMISSIONS')")
    @Transactional(readOnly = true)
    public List<PermissionView> permissions() {
        return permissionsRepository.findAll(Sort.by("name")).stream()
                .map(permission -> new PermissionView(permission.getId(), permission.getName()))
                .toList();
    }

    @GetMapping("/audit-logs")
    @PreAuthorize("hasAuthority('ADMIN_MANAGE_USERS')")
    @Transactional(readOnly = true)
    public PageResult<AuditView> auditLogs(@RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "20") int size) {
        return PageResult.from(auditService.findLogs(pageRequest(page, size)).map(AuditView::from));
    }

    private User findUser(UUID id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }

    private Roles findRole(UUID id) {
        return rolesRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Role not found"));
    }

    private Set<Roles> resolveRoles(Set<UUID> roleIds) {
        Set<UUID> ids = roleIds == null || roleIds.isEmpty()
                ? rolesRepository.findRolesByName(SYSTEM_ROLE_USER).map(role -> Set.of(role.getId()))
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Default USER role is not configured"))
                : roleIds;
        List<Roles> roles = rolesRepository.findAllById(ids);
        if (roles.size() != ids.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "One or more roles do not exist");
        }
        return new HashSet<>(roles);
    }

    private Set<Permissions> resolvePermissions(Set<UUID> permissionIds) {
        if (permissionIds == null || permissionIds.isEmpty()) {
            return new HashSet<>();
        }
        List<Permissions> permissions = permissionsRepository.findAllById(permissionIds);
        if (permissions.size() != permissionIds.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "One or more permissions do not exist");
        }
        return new HashSet<>(permissions);
    }

    private UserView toUserView(User user) {
        Set<String> roles = roleNames(user);
        Set<String> permissions = user.getRole() == null ? Set.of() : user.getRole().stream()
                .filter(role -> role.getPermissions() != null)
                .flatMap(role -> role.getPermissions().stream())
                .map(Permissions::getName)
                .collect(Collectors.toSet());
        return new UserView(user.getId(), user.getEmail(), user.getFirstName(), user.getLastName(),
                user.isEnabled(), user.getCreatedAt(), user.getUpdatedAt(), roles, permissions);
    }

    private RoleView toRoleView(Roles role) {
        Set<PermissionView> permissions = role.getPermissions() == null ? Set.of() : role.getPermissions().stream()
                .map(permission -> new PermissionView(permission.getId(), permission.getName()))
                .collect(Collectors.toSet());
        return new RoleView(role.getId(), role.getName(), permissions);
    }

    private Set<String> roleNames(User user) {
        return user.getRole() == null ? Set.of() : user.getRole().stream()
                .map(Roles::getName)
                .collect(Collectors.toSet());
    }

    private boolean hasRole(User user, String roleName) {
        return roleNames(user).stream().anyMatch(role -> roleName.equalsIgnoreCase(role));
    }

    private boolean isSystemRole(String role) {
        return SYSTEM_ROLE_USER.equalsIgnoreCase(role) || SYSTEM_ROLE_ADMIN.equalsIgnoreCase(role);
    }

    private UUID actorId() {
        return jwtService.getCurrrentUser().getId();
    }

    private void revokeSessionsAfterCommit(UUID userId, boolean enabled) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                if (enabled) {
                    redisTemplate.delete(DISABLED_USER_PREFIX + userId);
                } else {
                    redisTemplate.opsForValue().set(DISABLED_USER_PREFIX + userId, Boolean.TRUE);
                    redisTemplate.delete(userId.toString());
                }
            }
        });
    }

    private String clientIp(HttpServletRequest request) {
        return request.getRemoteAddr();
    }

    private Pageable pageRequest(int page, int size) {
        if (page < 0 || size < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page must be non-negative and size must be positive");
        }
        return PageRequest.of(page, Math.min(size, 100), Sort.by(Sort.Direction.DESC, "createdAt"));
    }

    public record UserStats(long total, long active, long locked, long newLast7Days, long newLast30Days) {}

    public record UserView(UUID id, String email, String firstName, String lastName, boolean enabled,
                           LocalDateTime createdAt, LocalDateTime updatedAt, Set<String> roles,
                           Set<String> permissions) {}

    public record RoleView(UUID id, String name, Set<PermissionView> permissions) {}

    public record PermissionView(UUID id, String name) {}

    public record AuditView(UUID id, UUID adminUserId, String action, String targetType, String targetId,
                            String reason, String beforeState, String afterState, String ipAddress,
                            LocalDateTime createdAt) {
        static AuditView from(AdminAuditLog log) {
            return new AuditView(log.getId(), log.getAdminUserId(), log.getAction(), log.getTargetType(),
                    log.getTargetId(), log.getReason(), log.getBeforeState(), log.getAfterState(),
                    log.getIpAddress(), log.getCreatedAt());
        }
    }

    public record PageResult<T>(List<T> content, int page, int size, long totalElements,
                                int totalPages, boolean last) {
        static <T> PageResult<T> from(Page<T> result) {
            return new PageResult<>(result.getContent(), result.getNumber(), result.getSize(),
                    result.getTotalElements(), result.getTotalPages(), result.isLast());
        }
    }

    public record CreateUserRequest(@NotBlank @Email String email, @NotBlank @Size(min = 8) String password,
                                    @NotBlank String firstName, @NotBlank String lastName,
                                    Set<UUID> roleIds, @Size(max = 500) String reason) {}

    public record UserStatusRequest(@NotNull Boolean enabled, @NotBlank @Size(max = 500) String reason) {}

    public record UserRolesRequest(@NotEmpty Set<UUID> roleIds, @NotBlank @Size(max = 500) String reason) {}

    public record RoleRequest(@NotBlank @Size(max = 80) String name, Set<UUID> permissionIds,
                              @Size(max = 500) String reason) {}
}
