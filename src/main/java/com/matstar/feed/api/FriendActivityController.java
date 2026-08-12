package com.matstar.feed.api;

import com.matstar.auth.profile.principal.ProfilePrincipal;
import com.matstar.feed.api.dto.FriendActivityPageResponse;
import com.matstar.feed.service.FriendActivityQueryService;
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
@RequestMapping("/api/feed/friends")
@Validated
@RequiredArgsConstructor
public class FriendActivityController {

    private static final int MAX_LIMIT = 50;

    private final FriendActivityQueryService friendActivityQueryService;

    @GetMapping
    public ResponseDto<FriendActivityPageResponse> getFriendActivities(
            @AuthenticationPrincipal ProfilePrincipal profilePrincipal,
            @Positive @RequestParam(required = false) Long cursor,
            @Positive @RequestParam(defaultValue = "30") int limit
    ) {
        return ResponseDto.ofSuccess(
                SuccessMessage.OPERATION_SUCCESS,
                friendActivityQueryService.getFriendActivities(
                        profilePrincipal.profileId(),
                        cursor,
                        Math.min(limit, MAX_LIMIT)
                )
        );
    }
}
