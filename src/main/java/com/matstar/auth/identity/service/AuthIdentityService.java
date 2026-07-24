package com.matstar.auth.identity.service;

import com.matstar.auth.identity.entity.AuthIdentityEntity;
import com.matstar.auth.profile.entity.ProfileEntity;
import com.matstar.auth.identity.repository.AuthIdentityRepository;
import com.matstar.auth.profile.repository.ProfileRepository;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
@RequiredArgsConstructor
public class AuthIdentityService {

    private final ProfileRepository profileRepository;
    private final AuthIdentityRepository authIdentityRepository;

    @Transactional(readOnly = true)
    public Optional<AuthIdentityEntity> findByProviderAndProviderSubject(String provider, String providerSubject) {
        return authIdentityRepository.findByProviderAndProviderSubject(provider, providerSubject);
    }

    @Transactional
    public AuthIdentityEntity createIdentity(ProfileEntity profile, String provider, String providerSubject) {
        ProfileEntity savedProfile = profileRepository.save(profile);
        AuthIdentityEntity identity = new AuthIdentityEntity(savedProfile, provider, providerSubject);
        return authIdentityRepository.saveAndFlush(identity);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    // 동시 첫 로그인 경합으로 save가 실패한 뒤, 이미 생성된 identity를 다시 조회하는 복구용 helper
    public AuthIdentityEntity loadIdentityAfterConflict(String provider, String providerSubject) {
        return authIdentityRepository.findByProviderAndProviderSubject(provider, providerSubject)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.INTERNAL_SERVER_ERROR));
    }
}
