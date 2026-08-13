package com.matstar.rating.service;

import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.rating.api.dto.ProhibitedWordCreateRequest;
import com.matstar.rating.api.dto.ProhibitedWordResponse;
import com.matstar.rating.api.dto.ProhibitedWordUpdateRequest;
import com.matstar.rating.entity.ProhibitedWordEntity;
import com.matstar.rating.repository.ProhibitedWordRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class AdminProhibitedWordService {

    private static final int MAX_WORD_LENGTH = 100;

    private final ProhibitedWordRepository prohibitedWordRepository;

    @Transactional(readOnly = true)
    public List<ProhibitedWordResponse> getProhibitedWords() {
        return prohibitedWordRepository.findAllByOrderByIdAsc().stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public ProhibitedWordResponse createProhibitedWord(ProhibitedWordCreateRequest request) {
        String word = normalizeWord(request.word());
        ProhibitedWordEntity prohibitedWord = new ProhibitedWordEntity(
                word,
                ReviewTextNormalizer.normalizeForComparison(word)
        );
        return toResponse(save(prohibitedWord));
    }

    @Transactional
    public ProhibitedWordResponse updateProhibitedWord(Long prohibitedWordId, ProhibitedWordUpdateRequest request) {
        if (request.word() == null && request.active() == null) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }

        ProhibitedWordEntity prohibitedWord = prohibitedWordRepository.findById(prohibitedWordId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));
        String word = request.word() == null ? null : normalizeWord(request.word());
        String normalizedWord = word == null ? null : ReviewTextNormalizer.normalizeForComparison(word);
        prohibitedWord.update(word, normalizedWord, request.active());
        return toResponse(save(prohibitedWord));
    }

    private String normalizeWord(String word) {
        String normalizedWord = ReviewTextNormalizer.normalizeWhitespace(word);
        if (normalizedWord == null || normalizedWord.length() > MAX_WORD_LENGTH) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
        return normalizedWord;
    }

    private ProhibitedWordEntity save(ProhibitedWordEntity prohibitedWord) {
        try {
            return prohibitedWordRepository.saveAndFlush(prohibitedWord);
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(GlobalErrorCode.DUPLICATE_PROHIBITED_WORD);
        }
    }

    private ProhibitedWordResponse toResponse(ProhibitedWordEntity prohibitedWord) {
        return new ProhibitedWordResponse(
                prohibitedWord.getId(),
                prohibitedWord.getWord(),
                prohibitedWord.isActive(),
                prohibitedWord.getCreatedAt(),
                prohibitedWord.getUpdatedAt()
        );
    }
}
