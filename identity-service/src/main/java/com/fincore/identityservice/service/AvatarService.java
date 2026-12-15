package com.fincore.identityservice.service;

import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

public interface AvatarService {


    String saveAvatar(MultipartFile file, UUID userId);
    void deleteAvatar(String avatarUrl);
    ResponseEntity<Resource> getAvatar(String filename);
}
