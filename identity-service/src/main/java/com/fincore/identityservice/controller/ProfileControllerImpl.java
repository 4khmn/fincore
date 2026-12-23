package com.fincore.identityservice.controller;

import com.fincore.identityservice.controller.api.ProfileController;
import com.fincore.identityservice.dto.profile.ProfileMajorResponseDto;
import com.fincore.identityservice.dto.profile.ProfileMinorResponseDto;
import com.fincore.identityservice.dto.profile.ProfileUpdateDto;
import com.fincore.identityservice.security.UserPrincipal;
import com.fincore.identityservice.service.ProfileService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RequiredArgsConstructor
@RestController
@Slf4j
@RequestMapping("/api/v1/profiles")
public class ProfileControllerImpl implements ProfileController {


    private final ProfileService profileService;

    @GetMapping("/me")
    public ResponseEntity<ProfileMajorResponseDto> getMyProfile(@AuthenticationPrincipal UserPrincipal user) {
        log.info("GET /api/v1/profiles/me - Fetching major profile for user: {}", user.getUsername());
        ProfileMajorResponseDto myProfile = profileService.getMyProfile(user);
        log.info("GET /api/v1/profiles/me - Major profile: {} successfully fetched", myProfile.username());
        return ResponseEntity.status(200).body(myProfile);
    }

    @PutMapping("/me")
    public ResponseEntity<ProfileMajorResponseDto> updateMyProfile(@AuthenticationPrincipal UserPrincipal user,
                                                             @RequestBody @Valid ProfileUpdateDto dto) {
        log.info("PUT /api/v1/profiles/me - Update user with username: {}", user.getUsername());
        ProfileMajorResponseDto updatedProfile = profileService.updateMyProfile(user, dto);
        log.info("PUT /api/v1/profiles/me - User with username: {} was successfully updated", updatedProfile.username());
        return ResponseEntity.status(200).body(updatedProfile);
    }

    @GetMapping("/{username}")
    public ResponseEntity<ProfileMinorResponseDto> getProfileByUsername(@PathVariable("username") String username) {
        log.info("GET /api/v1/profiles/{} - Fetching minor profile for user: {}", username, username);
        ProfileMinorResponseDto profileByUsername = profileService.getProfileByUsername(username);
        log.info("GET /api/v1/profiles/{} - Minor profile: {} was successfully fetched", username, profileByUsername.username());
        return ResponseEntity.status(200).body(profileByUsername);
    }

    @PostMapping("/avatar")
    public ResponseEntity<ProfileMajorResponseDto> uploadAvatar(@AuthenticationPrincipal UserPrincipal user,
                                                                @RequestParam("file") MultipartFile file) {
        log.info("POST /api/v1/profiles/avatar - Upload avatar for user: {}", user.getUsername());
        ProfileMajorResponseDto updatedProfile = profileService.uploadAvatar(user, file);
        log.info("POST /api/v1/profiles/avatar - Avatar uploaded for user: {}", updatedProfile.username());
        return ResponseEntity.status(200).body(updatedProfile);
    }

    @DeleteMapping("/avatar")
    public ResponseEntity<Void> deleteAvatar(@AuthenticationPrincipal UserPrincipal user) {
        log.info("DELETE /api/v1/profiles/avatar - Delete avatar for user: {}", user.getUsername());
        profileService.deleteAvatar(user);
        log.info("DELETE /api/v1/profiles/avatar - Avatar deleted for user: {}", user.getUsername());
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }

}
