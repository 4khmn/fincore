package com.fincore.identityservice.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fincore.identityservice.dto.profile.ProfileMajorResponseDto;
import com.fincore.identityservice.dto.profile.ProfileMinorResponseDto;
import com.fincore.identityservice.dto.profile.ProfileUpdateDto;
import com.fincore.identityservice.repository.ProfileRepository;
import com.fincore.identityservice.repository.UserRepository;
import com.fincore.identityservice.security.UserPrincipal;
import com.fincore.identityservice.service.AvatarService;
import com.fincore.identityservice.service.ProfileProvider;
import com.fincore.identityservice.service.ProfileService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.jdbc.Sql;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@SpringBootTest
@Sql("/sql/profile/init_profile.sql")
class ProfileCacheIT extends BaseIT {

    private static final UUID USER_ID = UUID.fromString("123e4567-e89b-12d3-a456-426614174001");
    private static final String USERNAME = "ivan";
    private static final String CACHE_KEY = "fincore:identity:profiles:" + USERNAME;
    private static final String INITIAL_AVATAR_URL = "http://localhost:8081/api/v1/avatars/ivan_old.png";

    @Autowired
    private ProfileService profileService;

    @Autowired
    private ProfileProvider profileProvider;

    @MockitoSpyBean
    private UserRepository userRepository;

    @Autowired
    private ProfileRepository profileRepository;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private AvatarService avatarService;

    @BeforeEach
    void setUp() {
        redisTemplate.delete(CACHE_KEY);
    }

    @AfterEach
    void tearDown() {
        redisTemplate.delete(CACHE_KEY);
        profileRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void getProfileByUsername_shouldCacheProfileInRedis() throws Exception {
        assertThat(redisTemplate.hasKey(CACHE_KEY)).isFalse();

        ProfileMinorResponseDto result = profileService.getProfileByUsername(USERNAME);

        assertThat(result.username()).isEqualTo(USERNAME);
        assertThat(result.firstName()).isEqualTo("Ivan");
        assertThat(result.lastName()).isEqualTo("Petrov");
        assertThat(result.avatarUrl()).isEqualTo(INITIAL_AVATAR_URL);

        assertThat(redisTemplate.hasKey(CACHE_KEY)).isTrue();
        String cachedValue = redisTemplate.opsForValue().get(CACHE_KEY);
        JsonNode cachedProfile = objectMapper.readTree(cachedValue);
        assertThat(cachedProfile.path("username").asText()).isEqualTo(USERNAME);
        assertThat(cachedProfile.path("firstName").asText()).isEqualTo("Ivan");
        assertThat(cachedProfile.path("lastName").asText()).isEqualTo("Petrov");
        assertThat(cachedProfile.path("email").asText()).isEqualTo("ivan@example.com");
        assertThat(cachedProfile.path("role").asText()).isEqualTo("USER");
        assertThat(cachedProfile.path("createdAt").isTextual()).isTrue();

        Long ttlSeconds = redisTemplate.getExpire(CACHE_KEY, TimeUnit.SECONDS);
        assertThat(ttlSeconds).isPositive().isLessThanOrEqualTo(3600);
    }

    @Test
    void getProfileByUsername_shouldServeFromRedisWithoutQueryingDatabase() {
        assertThat(redisTemplate.hasKey(CACHE_KEY)).isFalse();

        ProfileMinorResponseDto firstResult = profileService.getProfileByUsername(USERNAME);
        assertThat(firstResult.firstName()).isEqualTo("Ivan");
        assertThat(redisTemplate.hasKey(CACHE_KEY)).isTrue();

        profileRepository.deleteAll();
        userRepository.deleteAll();
        clearInvocations(userRepository);

        ProfileMajorResponseDto secondResult = profileProvider.getByUsername(USERNAME);

        assertThat(secondResult.username()).isEqualTo(USERNAME);
        assertThat(secondResult.firstName()).isEqualTo("Ivan");
        verifyNoInteractions(userRepository);
        assertThat(redisTemplate.hasKey(CACHE_KEY)).isTrue();
    }

    @Test
    void updateMyProfile_shouldEvictProfileFromRedis() {
        assertThat(redisTemplate.hasKey(CACHE_KEY)).isFalse();
        profileService.getProfileByUsername(USERNAME);
        assertThat(redisTemplate.hasKey(CACHE_KEY)).isTrue();

        ProfileMajorResponseDto updated = profileService.updateMyProfile(
                userPrincipal(),
                new ProfileUpdateDto("Petr", "Sidorov", "updated bio", "petr@example.com", null)
        );

        assertThat(updated.firstName()).isEqualTo("Petr");
        assertThat(updated.lastName()).isEqualTo("Sidorov");
        assertThat(redisTemplate.hasKey(CACHE_KEY)).isFalse();

        ProfileMajorResponseDto reloaded = profileProvider.getByUsername(USERNAME);
        assertThat(reloaded.firstName()).isEqualTo("Petr");
        assertThat(reloaded.lastName()).isEqualTo("Sidorov");
        assertThat(reloaded.email()).isEqualTo("petr@example.com");
        assertThat(redisTemplate.hasKey(CACHE_KEY)).isTrue();
    }

    @Test
    void uploadAvatar_shouldEvictProfileFromRedis() {
        assertThat(redisTemplate.hasKey(CACHE_KEY)).isFalse();
        profileService.getProfileByUsername(USERNAME);
        assertThat(redisTemplate.hasKey(CACHE_KEY)).isTrue();

        String newAvatarUrl = "http://localhost:8081/api/v1/avatars/ivan_new.png";
        when(avatarService.saveAvatar(any(), eq(USER_ID))).thenReturn(newAvatarUrl);
        MockMultipartFile file = new MockMultipartFile("file", "avatar.png", "image/png", new byte[]{1, 2, 3});

        ProfileMajorResponseDto updated = profileService.uploadAvatar(userPrincipal(), file);

        assertThat(updated.avatarUrl()).isEqualTo(newAvatarUrl);
        assertThat(redisTemplate.hasKey(CACHE_KEY)).isFalse();
    }

    @Test
    void deleteAvatar_shouldEvictProfileFromRedis() {
        assertThat(redisTemplate.hasKey(CACHE_KEY)).isFalse();
        profileService.getProfileByUsername(USERNAME);
        assertThat(redisTemplate.hasKey(CACHE_KEY)).isTrue();

        profileService.deleteAvatar(userPrincipal());

        assertThat(redisTemplate.hasKey(CACHE_KEY)).isFalse();
        ProfileMajorResponseDto reloaded = profileProvider.getByUsername(USERNAME);
        assertThat(reloaded.avatarUrl()).isNull();
        assertThat(redisTemplate.hasKey(CACHE_KEY)).isTrue();
    }

    private UserPrincipal userPrincipal() {
        return new UserPrincipal(
                USER_ID,
                USERNAME,
                "hashed-password",
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );
    }
}
