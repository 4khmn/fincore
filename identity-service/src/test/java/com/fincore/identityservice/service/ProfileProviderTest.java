package com.fincore.identityservice.service;

import com.fincore.identityservice.dto.profile.ProfileMajorResponseDto;
import com.fincore.identityservice.entity.User;
import com.fincore.identityservice.entity.enums.Role;
import com.fincore.identityservice.mapper.UserProfileMapper;
import com.fincore.identityservice.repository.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfileProviderTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private UserProfileMapper mapper;

    @InjectMocks
    private ProfileProvider profileProvider;

    @Test
    void getByUsername_shouldLoadUserAndMapToMajorProfileDto() {
        User user = new User();
        user.setUsername("ivan");
        user.setRole(Role.USER);

        ProfileMajorResponseDto expected = new ProfileMajorResponseDto(
                "ivan",
                "Ivan",
                "Petrov",
                "bio",
                "ivan@example.com",
                "+79991234567",
                "http://localhost:8081/avatars/ivan.jpg",
                Role.USER,
                LocalDateTime.of(2026, 12, 23, 11, 30)
        );

        when(userRepository.findByUsername("ivan")).thenReturn(Optional.of(user));
        when(mapper.toMajorProfileDto(user)).thenReturn(expected);

        ProfileMajorResponseDto result = profileProvider.getByUsername("ivan");

        assertThat(result).isEqualTo(expected);
        verify(userRepository).findByUsername("ivan");
        verify(mapper).toMajorProfileDto(user);
    }

    @Test
    void getByUsername_shouldThrowEntityNotFoundException_whenUserMissing() {
        when(userRepository.findByUsername("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> profileProvider.getByUsername("missing"))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessage("User with username missing not found");

        verify(userRepository).findByUsername("missing");
        verifyNoInteractions(mapper);
    }
}
