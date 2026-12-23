package com.fincore.identityservice.service.impl;

import com.fincore.identityservice.cache.CacheNames;
import com.fincore.identityservice.dto.profile.ProfileMajorResponseDto;
import com.fincore.identityservice.dto.profile.ProfileMinorResponseDto;
import com.fincore.identityservice.dto.profile.ProfileUpdateDto;
import com.fincore.identityservice.entity.User;
import com.fincore.identityservice.entity.Profile;
import com.fincore.identityservice.exception.AlreadyExistsException;
import com.fincore.identityservice.mapper.UserProfileMapper;
import com.fincore.identityservice.repository.ProfileRepository;
import com.fincore.identityservice.repository.UserRepository;
import com.fincore.identityservice.security.UserPrincipal;
import com.fincore.identityservice.service.AvatarService;
import com.fincore.identityservice.service.ProfileProvider;
import com.fincore.identityservice.service.ProfileService;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@RequiredArgsConstructor
@Service
@Slf4j
public class ProfileServiceImpl implements ProfileService {

    private final UserRepository userRepository;
    private final ProfileRepository profileRepository;
    private final UserProfileMapper mapper;
    private final AvatarService avatarService;
    private final ProfileProvider profileProvider;

    @Override
    @Transactional(readOnly = true)
    public ProfileMajorResponseDto getMyProfile(UserPrincipal userPrincipal) {
        log.info("Fetching major profile for user: {}", userPrincipal.getUsername());
        ProfileMajorResponseDto profile = profileProvider.getByUsername(userPrincipal.getUsername());
        log.info("Major profile for user: {} was successfully fetched", userPrincipal.getUsername());
        return profile;
    }

    @Override
    @Transactional(readOnly = true)
    public ProfileMinorResponseDto getProfileByUsername(String username) {
        log.info("Fetching minor profile for user: {}", username);
        ProfileMajorResponseDto profile = profileProvider.getByUsername(username);
        ProfileMinorResponseDto result = mapper.toMinorProfileDto(profile);
        log.info("Minor profile for user: {} was successfully fetched", username);
        return result;
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = CacheNames.PROFILES, key = "#root.args[0].username")
    public ProfileMajorResponseDto updateMyProfile(UserPrincipal userPrincipal, ProfileUpdateDto dto) {
        log.info("Updating profile for user: {}", userPrincipal.getUsername());
        User user = userRepository.findByUsername(userPrincipal.getUsername()).orElseThrow(
                () -> new EntityNotFoundException("User with username " + userPrincipal.getUsername() + " not found")
        );

        validUpdateProfile(user, dto);
        mapper.updateEntityFromDto(dto, user.getProfile());

        userRepository.save(user);
        log.info("Profile for user: {} was successfully updated", userPrincipal.getUsername());
        return mapper.toMajorProfileDto(user);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = CacheNames.PROFILES, key = "#root.args[0].username")
    public ProfileMajorResponseDto uploadAvatar(UserPrincipal userPrincipal, MultipartFile file) {
        log.info("Uploading avatar for user: {}, filename: {}", userPrincipal.getUsername(), file.getOriginalFilename());
        User user = userRepository.findByUsername(userPrincipal.getUsername()).orElseThrow(
                () -> new EntityNotFoundException("User with username " + userPrincipal.getUsername() + " not found")
        );

        Profile profile = user.getProfile();
        if (profile == null) {
            throw new EntityNotFoundException("Profile for user " + userPrincipal.getUsername() + " not found");
        }

        if (profile.getAvatarUrl() != null) {
            avatarService.deleteAvatar(profile.getAvatarUrl());
        }

        String avatarUrl = avatarService.saveAvatar(file, user.getId());
        profile.setAvatarUrl(avatarUrl);
        userRepository.save(user);
        log.info("Avatar for user: {} was successfully uploaded: {}", userPrincipal.getUsername(), avatarUrl);

        return mapper.toMajorProfileDto(user);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = CacheNames.PROFILES, key = "#root.args[0].username")
    public void deleteAvatar(UserPrincipal userPrincipal) {
        log.info("Deleting avatar for user: {}", userPrincipal.getUsername());
        User user = userRepository.findByUsername(userPrincipal.getUsername()).orElseThrow(
                () -> new EntityNotFoundException("User with username " + userPrincipal.getUsername() + " not found")
        );

        Profile profile = user.getProfile();
        if (profile != null && profile.getAvatarUrl() != null) {
            avatarService.deleteAvatar(profile.getAvatarUrl());
            profile.setAvatarUrl(null);
            userRepository.save(user);
        }
        log.info("Avatar for user: {} was successfully deleted", userPrincipal.getUsername());
    }


    private void validUpdateProfile(User user, ProfileUpdateDto dto) {
        if (dto.email() != null && profileRepository.existsByEmailAndUserNot(dto.email(), user)) {
            throw new AlreadyExistsException("User with this email already exist");
        }
        if (dto.phoneNumber() != null && profileRepository.existsByPhoneNumberAndUserNot(dto.phoneNumber(), user)) {
            throw new AlreadyExistsException("User with this phoneNumber already exist");
        }
    }
}
