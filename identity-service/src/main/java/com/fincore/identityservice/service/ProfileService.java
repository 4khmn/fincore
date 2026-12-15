package com.fincore.identityservice.service;

import com.fincore.identityservice.dto.profile.ProfileMajorResponseDto;
import com.fincore.identityservice.dto.profile.ProfileMinorResponseDto;
import com.fincore.identityservice.dto.profile.ProfileUpdateDto;
import com.fincore.identityservice.security.UserPrincipal;
import org.springframework.web.multipart.MultipartFile;

public interface ProfileService {
    ProfileMajorResponseDto getMyProfile(UserPrincipal user);
    ProfileMinorResponseDto getProfileByUsername(String username);
    ProfileMajorResponseDto updateMyProfile(UserPrincipal user, ProfileUpdateDto dto);
    ProfileMajorResponseDto uploadAvatar(UserPrincipal user, MultipartFile file);
    void deleteAvatar(UserPrincipal user);
}
