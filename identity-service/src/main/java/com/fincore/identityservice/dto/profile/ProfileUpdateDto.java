package com.fincore.identityservice.dto.profile;

import com.fincore.identityservice.entity.enums.Role;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;

public record ProfileUpdateDto(
        @Size(max = 64) String firstName,
        @Size(max = 64) String lastName,
        @Size(max = 512) String bio,
        @Email String email,
        @Pattern(regexp = "^\\+?[0-9\\s()-]{7,32}$") String phoneNumber
) {
}
