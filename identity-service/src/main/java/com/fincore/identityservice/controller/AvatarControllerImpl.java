package com.fincore.identityservice.controller;

import com.fincore.identityservice.controller.api.AvatarController;
import com.fincore.identityservice.service.AvatarService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/avatars")
@RequiredArgsConstructor
@Slf4j
public class AvatarControllerImpl implements AvatarController {

    private final AvatarService avatarService;

    @GetMapping("/{filename}")
    @Override
    public ResponseEntity<Resource> getAvatar(@PathVariable("filename") String filename) {
        log.info("GET /api/v1/avatars/{} - avatar requested", filename);
        ResponseEntity<Resource> response = avatarService.getAvatar(filename);
        log.info("GET /api/v1/avatars/{} - avatar served", filename);
        return response;
    }
}
