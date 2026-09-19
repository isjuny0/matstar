package com.matstar.auth.login.repository;

import com.matstar.auth.login.entity.AppleRefreshTokenEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppleRefreshTokenRepository extends JpaRepository<AppleRefreshTokenEntity, Long> {
}
