package com.matstar.auth.admin.repository;

import com.matstar.auth.admin.entity.AdminSessionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AdminSessionRepository extends JpaRepository<AdminSessionEntity, Long> {

    Optional<AdminSessionEntity> findByTokenHash(String tokenHash);
}
