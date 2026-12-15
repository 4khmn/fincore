package com.fincore.identityservice.service;

import com.fincore.identityservice.config.AvatarProperties;
import com.fincore.identityservice.exception.AvatarStorageException;
import com.fincore.identityservice.exception.ResourceNotFoundException;
import com.fincore.identityservice.service.impl.AvatarServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AvatarServiceTest {

    @TempDir
    Path tempDir;

    private AvatarService avatarService;
    private AvatarProperties properties;

    @BeforeEach
    void setUp() {
        properties = new AvatarProperties(
                tempDir.toString(),
                "http://localhost:8080",
                5_242_880L,
                java.util.List.of("image/jpeg", "image/png", "image/webp")
        );
        avatarService = new AvatarServiceImpl(properties);
    }

    @AfterEach
    void cleanup() throws IOException {
        try (var stream = Files.walk(tempDir)) {
            stream
                    .sorted(java.util.Comparator.reverseOrder())
                    .map(Path::toFile)
                    .forEach(java.io.File::delete);
        }
    }

    @Test
    void saveAvatar_Success() {
        MultipartFile file = createMockFile("test.jpg", "image/jpeg", new byte[]{1, 2, 3});
        UUID userId = UUID.randomUUID();

        String url = avatarService.saveAvatar(file, userId);

        assertNotNull(url);
        assertTrue(url.startsWith("http://localhost:8080/api/v1/avatars/"));
        assertTrue(url.endsWith(".jpg"));
        assertTrue(Files.exists(Path.of(tempDir.toString(), url.substring(url.lastIndexOf('/') + 1))));
    }

    @Test
    void saveAvatar_EmptyFile_Throws() {
        MultipartFile file = createMockFile("test.jpg", "image/jpeg", new byte[0]);
        when(file.isEmpty()).thenReturn(true);

        assertThrows(AvatarStorageException.class, () -> avatarService.saveAvatar(file, UUID.randomUUID()));
    }

    @Test
    void saveAvatar_UnsupportedType_Throws() {
        MultipartFile file = createMockFile("test.txt", "text/plain", new byte[]{1, 2, 3});
        UUID userId = UUID.randomUUID();

        assertThrows(AvatarStorageException.class, () -> avatarService.saveAvatar(file, userId));
    }

    @Test
    void saveAvatar_TooLarge_Throws() {
        MultipartFile file = mock(MultipartFile.class);
        when(file.getOriginalFilename()).thenReturn("test.jpg");
        when(file.getContentType()).thenReturn("image/jpeg");
        when(file.getSize()).thenReturn(10_000_000L);
        when(file.isEmpty()).thenReturn(false);
        try (MockedStatic<Files> mocked = mockStatic(Files.class)) {
            mocked.when(() -> Files.copy(any(InputStream.class), any(Path.class), any()))
                    .thenAnswer(inv -> {
                        InputStream is = inv.getArgument(0);
                        byte[] data = is.readAllBytes();
                        return data.length;
                    });
        }
        assertThrows(AvatarStorageException.class, () -> avatarService.saveAvatar(file, UUID.randomUUID()));
    }

    @Test
    void deleteAvatar_ExistingFile_Deletes() throws Exception {
        Path filePath = tempDir.resolve("test_avatar.jpg");
        Files.write(filePath, new byte[]{1, 2, 3});

        String url = "http://localhost:8080/api/v1/avatars/test_avatar.jpg";
        avatarService.deleteAvatar(url);

        assertFalse(Files.exists(filePath));
    }

    @Test
    void deleteAvatar_NullUrl_DoesNothing() {
        assertDoesNotThrow(() -> avatarService.deleteAvatar(null));
        assertDoesNotThrow(() -> avatarService.deleteAvatar(""));
    }

    @Test
    void deleteAvatar_NonExistentFile_DoesNotThrow() {
        assertDoesNotThrow(() -> avatarService.deleteAvatar("http://localhost:8080/api/v1/avatars/nonexistent.jpg"));
    }

    @Test
    void getAvatar_ExistingFile_Returns200() throws Exception {
        String filename = "test_avatar.jpg";
        Path filePath = tempDir.resolve(filename);
        Files.write(filePath, new byte[]{1, 2, 3});


        ResponseEntity<Resource> response = avatarService.getAvatar(filename);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        String dispositionFilename = response.getHeaders().getContentDisposition().getFilename();
        assertNotNull(dispositionFilename);
        assertTrue(dispositionFilename.endsWith(".jpg"));
        byte[] content = response.getBody().getInputStream().readAllBytes();
        assertArrayEquals(new byte[]{1, 2, 3}, content);
    }

    @Test
    void getAvatar_NonExistentFile_Returns404() {
        assertThrows(ResourceNotFoundException.class,
                () -> avatarService.getAvatar("nonexistent.jpg")
        );
    }

    private MultipartFile createMockFile(String filename, String contentType, byte[] content) {
        MultipartFile file = mock(MultipartFile.class);
        when(file.getOriginalFilename()).thenReturn(filename);
        when(file.getContentType()).thenReturn(contentType);
        when(file.getSize()).thenReturn((long) content.length);
        when(file.isEmpty()).thenReturn(content.length == 0);
        try {
            when(file.getInputStream()).thenReturn(new ByteArrayInputStream(content));
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        return file;
    }
}
