package com.intelliflow.service;

import com.intelliflow.dto.Dtos.AuthRequest;
import com.intelliflow.entity.User;
import com.intelliflow.repository.UserRepository;
import com.intelliflow.security.JwtService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;

/**
 * Register / login.
 * Passwords are BCrypt-hashed before saving and compared with
 * PasswordEncoder.matches() at login - the plain password is never stored.
 * A successful register/login returns a signed JWT for the frontend to send
 * as "Authorization: Bearer <token>" on protected routes.
 */
@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    public Map<String, Object> register(AuthRequest request) {
        if (users.findByEmail(request.email()).isPresent()) {
            throw new IllegalArgumentException("Email already registered");
        }
        User user = new User();
        user.setName(request.name() == null || request.name().isBlank() ? "User" : request.name());
        user.setEmail(request.email());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        users.save(user);
        return response(user);
    }

    public Map<String, Object> login(AuthRequest request) {
        User user = users.findByEmail(request.email())
                .orElseThrow(() -> new IllegalArgumentException("Invalid email or password"));
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new IllegalArgumentException("Invalid email or password");
        }
        return response(user);
    }

    private Map<String, Object> response(User user) {
        Map<String, Object> userInfo = new HashMap<>();
        userInfo.put("id", user.getId());
        userInfo.put("name", user.getName());
        userInfo.put("email", user.getEmail());
        Map<String, Object> body = new HashMap<>();
        body.put("token", jwtService.generateToken(user.getEmail()));
        body.put("tokenType", "Bearer");
        body.put("user", userInfo);
        return body;
    }
}
