package com.matstar.auth.repository;

import com.matstar.auth.entity.AuthIdentityEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AuthIdentityRepository extends JpaRepository<AuthIdentityEntity, Long> {

    Optional<AuthIdentityEntity> findByProviderAndProviderSubject(String provider, String providerSubject);

    void deleteByProfileId(Long profileId);
}
