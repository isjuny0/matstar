package com.matstar.friend.api;

import com.matstar.auth.profile.principal.ProfilePrincipal;
import com.matstar.friend.api.dto.FriendResponse;
import com.matstar.friend.service.FriendQueryService;
import com.matstar.friend.service.FriendRelationService;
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

    private final FriendQueryService friendQueryService;
    private final FriendRelationService friendRelationService;

    @GetMapping
    public ResponseDto<List<FriendResponse>> getFriends(
            @AuthenticationPrincipal ProfilePrincipal profilePrincipal
    ) {
        return ResponseDto.ofSuccess(
                SuccessMessage.OPERATION_SUCCESS,
                friendQueryService.getFriends(profilePrincipal.profileId())
        );
    }

    @DeleteMapping("/{friendProfileId}")
    public ResponseDto<Void> deleteFriendRelation(
            @AuthenticationPrincipal ProfilePrincipal profilePrincipal,
            @Positive @PathVariable Long friendProfileId
    ) {
        friendRelationService.deleteFriendRelation(profilePrincipal.profileId(), friendProfileId);
        return ResponseDto.ofSuccess(SuccessMessage.DELETE_SUCCESS);
    }
}
