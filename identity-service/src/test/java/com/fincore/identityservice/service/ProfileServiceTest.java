package com.fincore.identityservice.service;

import com.fincore.identityservice.dto.profile.ProfileMajorResponseDto;
import com.fincore.identityservice.dto.profile.ProfileMinorResponseDto;
import com.fincore.identityservice.dto.profile.ProfileUpdateDto;
import com.fincore.identityservice.entity.Profile;
import com.fincore.identityservice.entity.User;
import com.fincore.identityservice.entity.enums.Role;
import com.fincore.identityservice.mapper.UserProfileMapper;
import com.fincore.identityservice.repository.ProfileRepository;
import com.fincore.identityservice.repository.UserRepository;
import com.fincore.identityservice.security.UserPrincipal;
import com.fincore.identityservice.service.impl.ProfileServiceImpl;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.AssertionsForClassTypes.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class ProfileServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private UserProfileMapper mapper;

    @Mock
    private AvatarService avatarService;

    @Mock
    private ProfileProvider profileProvider;

    @InjectMocks
    private ProfileServiceImpl profileService;

    @Test
    void getMyProfile_Success() {
        User user = new User();
        user.setUsername("test");
        user.setRole(Role.USER);
        UserPrincipal userPrincipal = UserPrincipal.create(user);
        ProfileMajorResponseDto expected = new ProfileMajorResponseDto(
                "test",
                "firstName",
                "lastName",
                "bio",
                "email",
                "phoneNumber",
                "avatarUrl",
                Role.USER,
                LocalDateTime.now()
        );
        given(profileProvider.getByUsername(userPrincipal.getUsername())).willReturn(expected);

        ProfileMajorResponseDto actual = profileService.getMyProfile(userPrincipal);

        assertNotNull(actual);
        assertEquals(expected, actual);
        verify(profileProvider).getByUsername(userPrincipal.getUsername());
        verifyNoInteractions(mapper);
    }

    @Test
    void getMyProfile_Return404_WhenUserNotFound() {
        User user = new User();
        user.setUsername("test");
        user.setRole(Role.USER);
        UserPrincipal userPrincipal = UserPrincipal.create(user);
        given(profileProvider.getByUsername(userPrincipal.getUsername()))
                .willThrow(new EntityNotFoundException("User with username " + userPrincipal.getUsername() + " not found"));

        assertThatThrownBy(() -> profileService.getMyProfile(userPrincipal))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessage("User with username " + userPrincipal.getUsername() + " not found");

        verify(profileProvider).getByUsername(userPrincipal.getUsername());
        verifyNoInteractions(mapper);
    }

    @Test
    void getProfileByUsername_Success() {
        ProfileMajorResponseDto profile = new ProfileMajorResponseDto(
                "test",
                "firstName",
                "lastName",
                "bio",
                "email",
                "phoneNumber",
                "avatarUrl",
                Role.USER,
                LocalDateTime.now()
        );
        ProfileMinorResponseDto expected = new ProfileMinorResponseDto(
                "test",
                "firstName",
                "lastName",
                "bio",
                "email",
                LocalDateTime.now()
        );
        given(profileProvider.getByUsername("test")).willReturn(profile);
        given(mapper.toMinorProfileDto(profile)).willReturn(expected);

        ProfileMinorResponseDto actual = profileService.getProfileByUsername("test");

        assertNotNull(actual);
        assertEquals(expected, actual);
        verify(profileProvider).getByUsername("test");
        verify(mapper).toMinorProfileDto(profile);
    }

    @Test
    void getProfileByUsername_Return404_WhenUserNotFound() {
        given(profileProvider.getByUsername("test"))
                .willThrow(new EntityNotFoundException("User with username test not found"));

        assertThatThrownBy(() -> profileService.getProfileByUsername("test"))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessage("User with username test not found");

        verify(profileProvider).getByUsername("test");
        verifyNoInteractions(mapper);
    }

    @Test
    void updateProfile_Success() {
        User user = new User();
        user.setUsername("test");
        user.setRole(Role.USER);
        user.setProfile(new Profile());
        UserPrincipal userPrincipal = UserPrincipal.create(user);
        ProfileMajorResponseDto expected = new ProfileMajorResponseDto(
                "test",
                "newFirstName",
                "newLastName",
                "bio",
                "email",
                "phoneNumber",
                "avatarUrl",
                Role.USER,
                LocalDateTime.now()
        );

        ProfileUpdateDto inputDto = new ProfileUpdateDto(
                "newFirstName",
                "newLastName",
                null,
                null,
                null
        );
        given(userRepository.findByUsername(userPrincipal.getUsername())).willReturn(Optional.of(user));
        given(mapper.toMajorProfileDto(user)).willReturn(expected);

        ProfileMajorResponseDto actual = profileService.updateMyProfile(userPrincipal, inputDto);

        assertNotNull(actual);
        assertEquals(expected, actual);
        verify(userRepository).findByUsername(userPrincipal.getUsername());
        verify(mapper).toMajorProfileDto(user);
        verify(mapper).updateEntityFromDto(inputDto, user.getProfile());
        verify(userRepository).save(user);
    }

    @Test
    void updateProfile_Return404_WhenUserNotFound() {
        User user = new User();
        user.setUsername("test");
        user.setRole(Role.USER);
        UserPrincipal userPrincipal = UserPrincipal.create(user);

        ProfileUpdateDto inputDto = new ProfileUpdateDto(
                "newFirstName",
                "newLastName",
                null,
                null,
                null
        );

        given(userRepository.findByUsername(userPrincipal.getUsername())).willReturn(Optional.empty());

        assertThatThrownBy(() -> profileService.updateMyProfile(userPrincipal, inputDto))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessage("User with username " + userPrincipal.getUsername() + " not found");

        verify(userRepository).findByUsername(userPrincipal.getUsername());
        verifyNoInteractions(mapper);
        verify(userRepository, never()).save(user);
    }

    @Test
    void uploadAvatar_Success() {
        User user = new User();
        user.setUsername("test");
        user.setRole(Role.USER);
        user.setProfile(new Profile());
        UserPrincipal userPrincipal = UserPrincipal.create(user);
        MultipartFile file = mock(MultipartFile.class);

        ProfileMajorResponseDto expected = new ProfileMajorResponseDto(
                "test",
                "firstName",
                "lastName",
                "bio",
                "email",
                "phoneNumber",
                "http://localhost:8081/avatars/test_avatar.jpg",
                Role.USER,
                LocalDateTime.now()
        );

        given(userRepository.findByUsername(userPrincipal.getUsername())).willReturn(Optional.of(user));
        given(avatarService.saveAvatar(file, user.getId())).willReturn("http://localhost:8081/avatars/test_avatar.jpg");
        given(mapper.toMajorProfileDto(user)).willReturn(expected);

        ProfileMajorResponseDto actual = profileService.uploadAvatar(userPrincipal, file);

        assertNotNull(actual);
        assertEquals(expected, actual);
        verify(userRepository).findByUsername(userPrincipal.getUsername());
        verify(avatarService).saveAvatar(file, user.getId());
        verify(userRepository).save(user);
        verify(mapper).toMajorProfileDto(user);
    }

    @Test
    void uploadAvatar_DeletesOldAvatar_WhenExists() {
        User user = new User();
        user.setUsername("test");
        user.setRole(Role.USER);
        Profile profile = new Profile();
        profile.setAvatarUrl("http://localhost:8081/avatars/old_avatar.jpg");
        user.setProfile(profile);
        UserPrincipal userPrincipal = UserPrincipal.create(user);
        MultipartFile file = mock(MultipartFile.class);

        given(userRepository.findByUsername(userPrincipal.getUsername())).willReturn(Optional.of(user));
        given(avatarService.saveAvatar(file, user.getId())).willReturn("http://localhost:8081/avatars/new_avatar.jpg");
        given(mapper.toMajorProfileDto(user)).willReturn(new ProfileMajorResponseDto(
                "test", "firstName", "lastName", "bio", "email", "phoneNumber",
                "http://localhost:8081/avatars/new_avatar.jpg", Role.USER, LocalDateTime.now()
        ));

        profileService.uploadAvatar(userPrincipal, file);

        verify(avatarService).deleteAvatar("http://localhost:8081/avatars/old_avatar.jpg");
        verify(avatarService).saveAvatar(file, user.getId());
    }

    @Test
    void uploadAvatar_Return404_WhenUserNotFound() {
        UserPrincipal userPrincipal = UserPrincipal.create(new User());
        MultipartFile file = mock(MultipartFile.class);

        given(userRepository.findByUsername(userPrincipal.getUsername())).willReturn(Optional.empty());

        assertThatThrownBy(() -> profileService.uploadAvatar(userPrincipal, file))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessage("User with username " + userPrincipal.getUsername() + " not found");

        verify(userRepository).findByUsername(userPrincipal.getUsername());
        verifyNoInteractions(avatarService);
    }

    @Test
    void deleteAvatar_Success() {
        User user = new User();
        user.setUsername("test");
        user.setRole(Role.USER);
        Profile profile = new Profile();
        profile.setAvatarUrl("http://localhost:8081/avatars/test_avatar.jpg");
        user.setProfile(profile);
        UserPrincipal userPrincipal = UserPrincipal.create(user);

        given(userRepository.findByUsername(userPrincipal.getUsername())).willReturn(Optional.of(user));

        profileService.deleteAvatar(userPrincipal);

        verify(avatarService).deleteAvatar("http://localhost:8081/avatars/test_avatar.jpg");
        verify(userRepository).save(user);
        assertNull(user.getProfile().getAvatarUrl());
    }

    @Test
    void deleteAvatar_NoAvatar_DoesNothing() {
        User user = new User();
        user.setUsername("test");
        user.setRole(Role.USER);
        user.setProfile(new Profile());
        UserPrincipal userPrincipal = UserPrincipal.create(user);

        given(userRepository.findByUsername(userPrincipal.getUsername())).willReturn(Optional.of(user));

        profileService.deleteAvatar(userPrincipal);

        verifyNoInteractions(avatarService);
        verify(userRepository, never()).save(user);
    }

    @Test
    void deleteAvatar_Return404_WhenUserNotFound() {
        UserPrincipal userPrincipal = UserPrincipal.create(new User());
        given(userRepository.findByUsername(userPrincipal.getUsername())).willReturn(Optional.empty());

        assertThatThrownBy(() -> profileService.deleteAvatar(userPrincipal))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessage("User with username " + userPrincipal.getUsername() + " not found");

        verify(userRepository).findByUsername(userPrincipal.getUsername());
        verifyNoInteractions(avatarService);
    }
}
