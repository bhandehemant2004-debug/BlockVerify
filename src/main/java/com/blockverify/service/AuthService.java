package com.blockverify.service;

import com.blockverify.dto.AuthResponse;
import com.blockverify.dto.LoginRequest;
import com.blockverify.dto.RegisterRequest;
import com.blockverify.entity.Role;
import com.blockverify.entity.User;
import com.blockverify.exception.ConflictException;
import com.blockverify.repository.UserRepository;
import com.blockverify.security.JwtUtil;
import com.blockverify.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Handles student registration and JWT-based authentication for all user roles.
 */
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtUtil jwtUtil;

    /**
     * Registers a new account strictly with {@link Role#STUDENT}.
     */
    @Transactional
    public AuthResponse registerStudent(RegisterRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new ConflictException("Email is already registered");
        }

        User student = User.builder()
                .fullName(request.fullName().trim())
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(request.password()))
                .role(Role.STUDENT)
                .enabled(Boolean.TRUE)
                .build();

        User saved = userRepository.save(student);
        return buildAuthResponse(new UserPrincipal(saved));
    }

    /**
     * Authenticates an existing user and issues a signed JWT.
     */
    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(normalizedEmail, request.password()));
        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
        return buildAuthResponse(principal);
    }

    private AuthResponse buildAuthResponse(UserPrincipal principal) {
        String token = jwtUtil.generateToken(principal);
        return new AuthResponse(
                token,
                "Bearer",
                jwtUtil.getExpirySeconds(),
                principal.getEmail(),
                principal.getFullName(),
                principal.getRole()
        );
    }
}
