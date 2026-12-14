package com.fincore.identityservice.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RegisterRequestDto(
        @NotBlank String username,
        @NotBlank @Size(min = 6) String password,
        @NotNull String firstName,
        @NotNull String  lastName
) {
}
