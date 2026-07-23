package com.matstar.rating.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.rating.api.dto.RatingResponse;
import com.matstar.rating.entity.IdempotencyRecordEntity;
import com.matstar.rating.repository.IdempotencyRecordRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;

@Service
@RequiredArgsConstructor
public class RatingIdempotencyService {

    private static final Duration IDEMPOTENCY_TTL = Duration.ofHours(24);

    private final IdempotencyRecordRepository idempotencyRecordRepository;
    private final ObjectMapper objectMapper;

    public String hashRequest(Long profileId, Long restaurantId, BigDecimal score, String review) {
        String payload = profileId + "|" + restaurantId + "|" + score.stripTrailingZeros().toPlainString() + "|" + (review == null ? "" : review);
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new ApiException(GlobalErrorCode.INTERNAL_SERVER_ERROR);
        }
    }

    @Transactional
    public IdempotencyRecordEntity claimOrLoad(Long profileId, String idempotencyKey, String requestHash, Instant now) {
        if (tryInsertIdempotencyRecord(profileId, idempotencyKey, requestHash, now)) {
            return loadExistingIdempotencyRecord(profileId, idempotencyKey);
        }

        IdempotencyRecordEntity existingRecord = loadExistingIdempotencyRecord(profileId, idempotencyKey);
        if (existingRecord == null) {
            if (tryInsertIdempotencyRecord(profileId, idempotencyKey, requestHash, now)) {
                return loadExistingIdempotencyRecord(profileId, idempotencyKey);
            }
            throw new ApiException(GlobalErrorCode.CONFLICT);
        }
        if (existingRecord.isExpired(now)) {
            idempotencyRecordRepository.delete(existingRecord);
            idempotencyRecordRepository.flush();
            if (tryInsertIdempotencyRecord(profileId, idempotencyKey, requestHash, now)) {
                return loadExistingIdempotencyRecord(profileId, idempotencyKey);
            }
            throw new ApiException(GlobalErrorCode.CONFLICT);
        }
        if (!existingRecord.getRequestHash().equals(requestHash)) {
            throw new ApiException(GlobalErrorCode.CONFLICT);
        }
        if (!existingRecord.isCompleted()) {
            throw new ApiException(GlobalErrorCode.CONFLICT);
        }
        return existingRecord;
    }

    public String serializeResponse(RatingResponse response) {
        try {
            return objectMapper.writeValueAsString(response);
        } catch (JsonProcessingException ex) {
            throw new ApiException(GlobalErrorCode.INTERNAL_SERVER_ERROR);
        }
    }

    public RatingResponse deserializeResponse(String responseBody) {
        try {
            return objectMapper.readValue(responseBody, RatingResponse.class);
        } catch (JsonProcessingException ex) {
            throw new ApiException(GlobalErrorCode.INTERNAL_SERVER_ERROR);
        }
    }

    private boolean tryInsertIdempotencyRecord(
            Long profileId,
            String idempotencyKey,
            String requestHash,
            Instant now
    ) {
        return idempotencyRecordRepository.insertIfAbsent(
                profileId,
                idempotencyKey,
                requestHash,
                now.plus(IDEMPOTENCY_TTL),
                now
        ) == 1;
    }

    private IdempotencyRecordEntity loadExistingIdempotencyRecord(Long profileId, String idempotencyKey) {
        return idempotencyRecordRepository.findByIdUserIdAndIdIdempotencyKey(profileId, idempotencyKey)
                .orElse(null);
    }
}
