package com.fincore.identityservice.service.impl;

import com.fincore.identityservice.dto.auth.LoginRequestDto;
import com.fincore.identityservice.dto.auth.LoginResponseDto;
import com.fincore.identityservice.dto.auth.RegisterRequestDto;
import com.fincore.identityservice.dto.auth.RegisterResponseDto;
import com.fincore.identityservice.entity.Profile;
import com.fincore.identityservice.entity.User;
import com.fincore.identityservice.exception.AlreadyExistsException;
import com.fincore.identityservice.mapper.AuthenticationMapper;
import com.fincore.identityservice.repository.UserRepository;
import com.fincore.identityservice.security.JwtService;
import com.fincore.identityservice.security.UserPrincipal;
import com.fincore.identityservice.service.AuthenticationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthenticationServiceImpl implements AuthenticationService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;
    private final AuthenticationMapper authenticationMapper;

    @Transactional
    public RegisterResponseDto register(RegisterRequestDto requestDto) {
        log.info("Registering user with username: {}", requestDto.username());
        if (userRepository.existsByUsername(requestDto.username())) {
            throw new AlreadyExistsException("Username is already in use");
        }

        User user = authenticationMapper.toUser(requestDto);
        user.setPasswordHash(passwordEncoder.encode(requestDto.password()));

        Profile profile = authenticationMapper.toProfile(requestDto);

        user.setProfile(profile);
        profile.setUser(user);
        user.setCreatedAt(LocalDateTime.now());
        User savedUser = userRepository.save(user);
        log.info("User with username: {} was successfully registered with id: {}", savedUser.getUsername(), savedUser.getId());
        return authenticationMapper.toRegisterResponseDto(savedUser);
    }

    @Transactional(readOnly = true)
    public LoginResponseDto login(LoginRequestDto requestDto) {
        log.info("Authenticating user with username: {}", requestDto.username());
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(requestDto.username(), requestDto.password())
        );

        User user = userRepository.findByUsername(requestDto.username())
                .orElseThrow(() -> new IllegalArgumentException("Invalid username or password"));

        UserPrincipal userPrincipal = UserPrincipal.create(user);
        String token = jwtService.generateToken(userPrincipal);
        log.info("User with username: {} was successfully authenticated with id: {}", user.getUsername(), user.getId());

        return new LoginResponseDto(token);
    }
}
