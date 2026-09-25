package com.matstar.auth.identity.repository;

import com.matstar.auth.identity.entity.AuthIdentityEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;

import java.util.Optional;

public interface AuthIdentityRepository extends JpaRepository<AuthIdentityEntity, Long> {

    @EntityGraph(attributePaths = "profile")
    Optional<AuthIdentityEntity> findByProviderAndProviderSubject(String provider, String providerSubject);

    boolean existsByProfileIdAndProvider(Long profileId, String provider);

    void deleteByProfileId(Long profileId);
}
