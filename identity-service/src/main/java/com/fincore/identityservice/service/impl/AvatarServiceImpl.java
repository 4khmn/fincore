package com.fincore.identityservice.service.impl;

import com.fincore.identityservice.config.AvatarProperties;
import com.fincore.identityservice.exception.AvatarStorageException;
import com.fincore.identityservice.exception.ResourceNotFoundException;
import com.fincore.identityservice.service.AvatarService;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

@Slf4j
@RequiredArgsConstructor
@Service
public class AvatarServiceImpl implements AvatarService {

    private final AvatarProperties properties;

    @PostConstruct
    public void init() {
        if (properties.getUploadDir() == null) {
            log.warn("Avatar upload directory is not configured. Avatar upload will fail until AVATAR_UPLOAD_DIR is set.");
            return;
        }
        try {
            Files.createDirectories(Paths.get(properties.getUploadDir()));
            log.info("Avatar upload directory initialized: {}", properties.getUploadDir());
        } catch (IOException e) {
            throw new AvatarStorageException("Failed to create upload directory", e);
        }
    }

    @Override
    public String saveAvatar(MultipartFile file, UUID userId) {
        log.info("Saving avatar for user: {}, filename: {}", userId, file.getOriginalFilename());
        validateFile(file);

        String filename = userId + "_" + UUID.randomUUID() + "_" + sanitizeFilename(file.getOriginalFilename());
        Path targetPath = Paths.get(properties.getUploadDir(), filename);

        try {
            Files.copy(file.getInputStream(), targetPath, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new AvatarStorageException("Failed to save avatar file", e);
        }

        log.info("Avatar saved for user: {} as: {}", userId, filename);
        return properties.getBaseUrl() + "/api/v1/avatars/" + filename;
    }

    @Override
    public void deleteAvatar(String avatarUrl) {
        if (avatarUrl == null || avatarUrl.isBlank()) {
            return;
        }

        String filename = extractFilename(avatarUrl);
        if (filename == null) {
            return;
        }

        log.info("Deleting avatar file: {}", filename);
        Path filePath = Paths.get(properties.getUploadDir(), filename);
        try {
            Files.deleteIfExists(filePath);
            log.info("Avatar file processed for deletion: {}", filename);
        } catch (IOException e) {
            log.warn("Failed to delete avatar file: {}", filename, e);
        }
    }

    @Override
    public ResponseEntity<Resource> getAvatar(String filename) {
        log.info("Fetching avatar file: {}", filename);
        if (properties.getUploadDir() == null) {
            throw new AvatarStorageException("Cannot get this resource for now");
        }

        Path filePath = Paths.get(properties.getUploadDir(), filename);
        if (!Files.exists(filePath)) {
            throw new ResourceNotFoundException("Avatar file" + filename + " not found");
        }

        Resource resource = new FileSystemResource(filePath.toFile());

        MediaType mediaType;
        try {
            String contentType = Files.probeContentType(filePath);
            mediaType = contentType != null
                    ? MediaType.parseMediaType(contentType)
                    : MediaType.APPLICATION_OCTET_STREAM;
        } catch (IOException e) {
            log.warn("Failed to determine content-type for avatar: {}", filename, e);
            mediaType = MediaType.APPLICATION_OCTET_STREAM;
        }

        ResponseEntity<Resource> response = ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + filename + "\"")
                .body(resource);
        log.info("Avatar file successfully served: {}", filename);
        return response;
    }

    private void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new AvatarStorageException("File is empty or missing");
        }

        String contentType = file.getContentType();
        if (contentType == null || !properties.getAllowedTypes().contains(contentType)) {
            throw new AvatarStorageException("Unsupported file type: " + contentType);
        }

        if (file.getSize() > properties.getMaxFileSize()) {
            throw new AvatarStorageException("File size exceeds limit of " + properties.getMaxFileSize() + " bytes");
        }
    }

    private String sanitizeFilename(String filename) {
        if (filename == null) {
            return "avatar";
        }
        return filename.replaceAll("[^a-zA-Z0-9.\\-_]", "_");
    }

    private String extractFilename(String avatarUrl) {
        try {
            String path = new java.net.URL(avatarUrl).getPath();
            String[] parts = path.split("/");
            return parts[parts.length - 1];
        } catch (Exception e) {
            return null;
        }
    }
}
