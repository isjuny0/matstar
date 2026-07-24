package com.matstar.auth.profile.repository;

import com.matstar.auth.profile.entity.ProfileEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ProfileRepository extends JpaRepository<ProfileEntity, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select profile from ProfileEntity profile where profile.id = :profileId")
    Optional<ProfileEntity> findByIdForUpdate(@Param("profileId") Long profileId);
}
