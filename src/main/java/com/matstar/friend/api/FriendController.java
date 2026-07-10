package com.matstar.friend.api;

import com.matstar.auth.domain.AuthenticatedProfile;
import com.matstar.friend.api.dto.FriendResponse;
import com.matstar.friend.service.FriendConnectionService;
import com.matstar.global.dto.ResponseDto;
import com.matstar.global.dto.SuccessMessage;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/follows")
@Validated
@RequiredArgsConstructor
public class FriendController {

    private final FriendConnectionService friendConnectionService;

    @GetMapping
    public ResponseDto<List<FriendResponse>> getFriends(
            @AuthenticationPrincipal AuthenticatedProfile authenticatedProfile
    ) {
        return ResponseDto.ofSuccess(
                SuccessMessage.OPERATION_SUCCESS,
                friendConnectionService.getFriends(authenticatedProfile.profileId())
        );
    }

    @DeleteMapping("/{friendProfileId}")
    public ResponseDto<Void> deleteFriendRelation(
            @AuthenticationPrincipal AuthenticatedProfile authenticatedProfile,
            @Positive @PathVariable Long friendProfileId
    ) {
        friendConnectionService.deleteFriendRelation(authenticatedProfile.profileId(), friendProfileId);
        return ResponseDto.ofSuccess(SuccessMessage.DELETE_SUCCESS);
    }
}
