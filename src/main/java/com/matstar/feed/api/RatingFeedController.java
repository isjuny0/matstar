package com.matstar.feed.api;

import com.matstar.auth.profile.principal.ProfilePrincipal;
import com.matstar.feed.api.dto.RatingFeedPageResponse;
import com.matstar.feed.service.RatingFeedQueryService;
import com.matstar.global.dto.ResponseDto;
import com.matstar.global.dto.SuccessMessage;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/feed")
@Validated
@RequiredArgsConstructor
public class RatingFeedController {

    private static final int MAX_SIZE = 50;

    private final RatingFeedQueryService ratingFeedQueryService;

    @GetMapping
    public ResponseDto<RatingFeedPageResponse> getFeed(
            @AuthenticationPrincipal ProfilePrincipal profilePrincipal,
            @RequestParam(required = false) String cursor,
            @Positive @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseDto.ofSuccess(
                SuccessMessage.OPERATION_SUCCESS,
                ratingFeedQueryService.getFeed(profilePrincipal.profileId(), cursor, Math.min(size, MAX_SIZE))
        );
    }
}
