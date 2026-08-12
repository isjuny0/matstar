package com.matstar.friend.repository;

import com.matstar.friend.entity.InviteLinkEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface InviteLinkRepository extends JpaRepository<InviteLinkEntity, Long> {

    Optional<InviteLinkEntity> findByToken(String token);

    boolean existsByToken(String token);

    @Query("""
            select inviteLink
            from InviteLinkEntity inviteLink
            where inviteLink.inviterId = :inviterProfileId
              and inviteLink.revokedAt is null
              and inviteLink.expiresAt > :now
              and inviteLink.useCount < inviteLink.maxUses
            order by inviteLink.createdAt desc, inviteLink.id desc
            """)
    List<InviteLinkEntity> findActiveByInviterId(
            @Param("inviterProfileId") Long inviterProfileId,
            @Param("now") Instant now,
            Pageable pageable
    );

    void deleteByInviterId(Long inviterId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select inviteLink from InviteLinkEntity inviteLink where inviteLink.token = :token")
    Optional<InviteLinkEntity> findByTokenForUpdate(@Param("token") String token);
}
