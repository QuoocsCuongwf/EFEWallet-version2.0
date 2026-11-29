package com.QuoocCuongwf.EFEWallet.AuthService.config;

import com.QuoocCuongwf.EFEWallet.AuthService.entity.Permissions;
import com.QuoocCuongwf.EFEWallet.AuthService.entity.Roles;
import com.QuoocCuongwf.EFEWallet.AuthService.entity.User;
import com.QuoocCuongwf.EFEWallet.AuthService.enums.Permission;
import com.QuoocCuongwf.EFEWallet.AuthService.repository.PermissionsRepository;
import com.QuoocCuongwf.EFEWallet.AuthService.repository.RolesReponsitory;
import com.QuoocCuongwf.EFEWallet.AuthService.repository.UserReponsitory;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class RoleInitializer implements ApplicationRunner {
    private static final UUID USER_ROLE_ID = UUID.fromString("22222222-2222-2222-2222-222222222001");
    private static final UUID ADMIN_ROLE_ID = UUID.fromString("22222222-2222-2222-2222-222222222002");
    private static final Set<String> USER_PERMISSIONS = Set.of(
            "VIEW_WALLET", "CREATE_WALLET", "UPDATE_WALLET", "TRANSFER", "DEPOSIT", "WITHDRAW",
            "VIEW_TRANSACTION", "VIEW_PROFILE", "UPDATE_PROFILE", "CHANGE_PASSWORD", "LOGOUT", "REFRESH_TOKEN"
    );

    private final PermissionsRepository permissionsRepository;
    private final RolesReponsitory rolesRepository;
    private final UserReponsitory userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.admin.bootstrap-email:}")
    private String bootstrapEmail;

    @Value("${app.admin.bootstrap-password:}")
    private String bootstrapPassword;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        Map<String, Permissions> permissions = Arrays.stream(Permission.values())
                .map(permission -> permissionsRepository.findByName(permission.name())
                        .orElseGet(() -> {
                            Permissions entity = new Permissions();
                            entity.setId(UUID.randomUUID());
                            entity.setName(permission.name());
                            return permissionsRepository.save(entity);
                        }))
                .collect(Collectors.toMap(Permissions::getName, Function.identity()));

        initializeRole("USER", USER_ROLE_ID,
                USER_PERMISSIONS.stream().map(permissions::get).collect(Collectors.toCollection(HashSet::new)));
        Roles adminRole = initializeRole("ADMIN", ADMIN_ROLE_ID, new HashSet<>(permissions.values()));
        bootstrapAdministrator(adminRole);
    }

    private Roles initializeRole(String name, UUID id, Set<Permissions> defaultPermissions) {
        Roles role = rolesRepository.findRolesByName(name).orElseGet(() -> {
            Roles created = new Roles();
            created.setId(id);
            created.setName(name);
            created.setPermissions(new HashSet<>(defaultPermissions));
            return created;
        });
        if (role.getPermissions() == null || role.getPermissions().isEmpty()) {
            role.setPermissions(new HashSet<>(defaultPermissions));
        }
        return rolesRepository.save(role);
    }

    private void bootstrapAdministrator(Roles adminRole) {
        boolean hasEmail = StringUtils.hasText(bootstrapEmail);
        boolean hasPassword = StringUtils.hasText(bootstrapPassword);
        if (!hasEmail && !hasPassword) {
            return;
        }
        if (!hasEmail || !hasPassword || bootstrapPassword.length() < 12) {
            throw new IllegalStateException(
                    "Configure both app.admin.bootstrap-email and a password of at least 12 characters");
        }

        String normalizedEmail = bootstrapEmail.trim().toLowerCase(Locale.ROOT);
        User user = userRepository.findUserByEmail(normalizedEmail).orElse(null);
        if (user != null) {
            Set<Roles> userRoles = user.getRole() == null ? new HashSet<>() : new HashSet<>(user.getRole());
            if (userRoles.add(adminRole)) {
                user.setRole(userRoles);
                userRepository.save(user);
            }
            return;
        }
        user = User.builder()
                .email(normalizedEmail)
                .password(passwordEncoder.encode(bootstrapPassword))
                .firstName("System")
                .lastName("Administrator")
                .enabled(true)
                .role(new HashSet<>(Set.of(adminRole)))
                .build();
        userRepository.save(user);
    }
}
