package com.matstar.rating.repository;

import com.matstar.rating.entity.ProhibitedWordEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface ProhibitedWordRepository extends JpaRepository<ProhibitedWordEntity, Long> {

    @Query("select prohibitedWord.normalizedWord from ProhibitedWordEntity prohibitedWord where prohibitedWord.active = true")
    List<String> findActiveNormalizedWords();

    List<ProhibitedWordEntity> findAllByOrderByIdAsc();
}
