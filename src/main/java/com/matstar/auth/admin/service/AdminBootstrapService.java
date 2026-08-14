package com.matstar.auth.admin.service;

import com.matstar.auth.admin.config.AdminProperties;
import com.matstar.auth.admin.entity.AdminUserEntity;
import com.matstar.auth.admin.repository.AdminUserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Component
@RequiredArgsConstructor
public class AdminBootstrapService implements ApplicationRunner {

    private final AdminProperties adminProperties;
    private final AdminUserRepository adminUserRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        String email = adminProperties.bootstrapEmail().trim().toLowerCase(Locale.ROOT);
        if (adminUserRepository.findByEmail(email).isEmpty()) {
            adminUserRepository.save(new AdminUserEntity(email, passwordEncoder.encode(adminProperties.bootstrapPassword())));
        }
    }
}
