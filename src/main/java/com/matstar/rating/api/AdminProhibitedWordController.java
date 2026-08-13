package com.matstar.rating.api;

import com.matstar.global.dto.ResponseDto;
import com.matstar.global.dto.SuccessMessage;
import com.matstar.rating.api.dto.ProhibitedWordCreateRequest;
import com.matstar.rating.api.dto.ProhibitedWordResponse;
import com.matstar.rating.api.dto.ProhibitedWordUpdateRequest;
import com.matstar.rating.service.AdminProhibitedWordService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin/prohibited-words")
@Validated
@RequiredArgsConstructor
public class AdminProhibitedWordController {

    private final AdminProhibitedWordService adminProhibitedWordService;

    @GetMapping
    public ResponseDto<List<ProhibitedWordResponse>> getProhibitedWords() {
        return ResponseDto.ofSuccess(
                SuccessMessage.OPERATION_SUCCESS,
                adminProhibitedWordService.getProhibitedWords()
        );
    }

    @PostMapping
    public ResponseDto<ProhibitedWordResponse> createProhibitedWord(
            @Valid @RequestBody ProhibitedWordCreateRequest request
    ) {
        return ResponseDto.ofSuccess(
                SuccessMessage.CREATE_SUCCESS,
                adminProhibitedWordService.createProhibitedWord(request)
        );
    }

    @PatchMapping("/{prohibitedWordId}")
    public ResponseDto<ProhibitedWordResponse> updateProhibitedWord(
            @Positive @PathVariable Long prohibitedWordId,
            @Valid @RequestBody ProhibitedWordUpdateRequest request
    ) {
        return ResponseDto.ofSuccess(
                SuccessMessage.UPDATE_SUCCESS,
                adminProhibitedWordService.updateProhibitedWord(prohibitedWordId, request)
        );
    }
}
