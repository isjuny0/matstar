package com.matstar.auth.repository;

import com.matstar.auth.entity.AuthIdentityEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;

import java.util.Optional;

public interface AuthIdentityRepository extends JpaRepository<AuthIdentityEntity, Long> {

    @EntityGraph(attributePaths = "profile")
    Optional<AuthIdentityEntity> findByProviderAndProviderSubject(String provider, String providerSubject);

    void deleteByProfileId(Long profileId);
}
