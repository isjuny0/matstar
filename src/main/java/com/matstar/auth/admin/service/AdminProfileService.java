package com.matstar.auth.admin.service;

import com.matstar.auth.token.service.RefreshTokenService;
import com.matstar.auth.profile.entity.ProfileEntity;
import com.matstar.auth.profile.repository.ProfileRepository;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AdminProfileService {

    private final ProfileRepository profileRepository;
    private final RefreshTokenService refreshTokenService;

    @Transactional
    public void suspendProfile(Long profileId) {
        ProfileEntity profile = loadProfileForUpdate(profileId);
        profile.suspend();
        refreshTokenService.revokeByProfileId(profileId);
    }

    @Transactional
    public void activateProfile(Long profileId) {
        ProfileEntity profile = loadProfileForUpdate(profileId);
        profile.activate();
    }

    private ProfileEntity loadProfileForUpdate(Long profileId) {
        return profileRepository.findByIdForUpdate(profileId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));
    }
}
