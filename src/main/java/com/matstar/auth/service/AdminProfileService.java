package com.matstar.auth.service;

import com.matstar.auth.config.AdminProperties;
import com.matstar.auth.entity.ProfileEntity;
import com.matstar.auth.repository.ProfileRepository;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AdminProfileService {

    private final AdminProperties adminProperties;
    private final ProfileRepository profileRepository;
    private final RefreshTokenService refreshTokenService;

    @Transactional
    public void suspendProfile(String adminToken, Long profileId) {
        verifyAdminToken(adminToken);
        ProfileEntity profile = loadProfileForUpdate(profileId);
        profile.suspend();
        refreshTokenService.revokeByProfileId(profileId);
    }

    @Transactional
    public void activateProfile(String adminToken, Long profileId) {
        verifyAdminToken(adminToken);
        ProfileEntity profile = loadProfileForUpdate(profileId);
        profile.activate();
    }

    private void verifyAdminToken(String adminToken) {
        if (adminToken == null || adminToken.isBlank() || !adminProperties.token().equals(adminToken)) {
            throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
        }
    }

    private ProfileEntity loadProfileForUpdate(Long profileId) {
        return profileRepository.findByIdForUpdate(profileId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));
    }
}
