package com.fincore.identityservice.service;

import com.fincore.identityservice.cache.CacheNames;
import com.fincore.identityservice.dto.profile.ProfileMajorResponseDto;
import com.fincore.identityservice.entity.User;
import com.fincore.identityservice.mapper.UserProfileMapper;
import com.fincore.identityservice.repository.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ProfileProvider {

    private final UserRepository userRepository;
    private final UserProfileMapper mapper;

    @Cacheable(cacheNames = CacheNames.PROFILES, key = "#root.args[0]")
    public ProfileMajorResponseDto getByUsername(String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new EntityNotFoundException(
                        "User with username " + username + " not found"
                ));
        return mapper.toMajorProfileDto(user);
    }
}
