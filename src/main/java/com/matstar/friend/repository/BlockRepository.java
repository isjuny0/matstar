package com.matstar.friend.repository;

import com.matstar.friend.entity.BlockEntity;
import com.matstar.friend.entity.BlockId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface BlockRepository extends JpaRepository<BlockEntity, BlockId> {

    boolean existsByBlockerIdAndBlockedId(Long blockerId, Long blockedId);

    void deleteByBlockerIdAndBlockedId(Long blockerId, Long blockedId);

    List<BlockEntity> findAllByBlockerIdOrderByCreatedAtDesc(Long blockerId);

    @Modifying
    @Query("""
            delete from BlockEntity block
            where block.blockerId = :profileId
               or block.blockedId = :profileId
            """)
    void deleteByProfileIdInEitherDirection(@Param("profileId") Long profileId);

    @Query("""
            select case when count(block) > 0 then true else false end
            from BlockEntity block
            where (block.blockerId = :firstProfileId and block.blockedId = :secondProfileId)
               or (block.blockerId = :secondProfileId and block.blockedId = :firstProfileId)
            """)
    boolean existsBetween(
            @Param("firstProfileId") Long firstProfileId,
            @Param("secondProfileId") Long secondProfileId
    );
}
