package com.matstar.friend.repository;

import com.matstar.friend.entity.InviteLinkEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface InviteLinkRepository extends JpaRepository<InviteLinkEntity, Long> {

    Optional<InviteLinkEntity> findByToken(String token);

    boolean existsByToken(String token);

    void deleteByInviterId(Long inviterId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select inviteLink from InviteLinkEntity inviteLink where inviteLink.token = :token")
    Optional<InviteLinkEntity> findByTokenForUpdate(@Param("token") String token);
}
