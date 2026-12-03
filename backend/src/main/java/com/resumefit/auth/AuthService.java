package com.resumefit.auth;

import com.resumefit.auth.AuthDtos.AuthResponse;
import com.resumefit.auth.AuthDtos.LoginRequest;
import com.resumefit.auth.AuthDtos.RegisterRequest;
import com.resumefit.auth.AuthDtos.UserDto;
import com.resumefit.common.error.ConflictException;
import com.resumefit.common.error.NotFoundException;
import com.resumefit.security.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final UserMapper userMapper;

    /** Hash of a random string: checked when the email is unknown so both paths take the same time. */
    private String dummyHash;

    @Transactional
    public AuthResponse register(RegisterRequest req) {
        String email = normalize(req.email());
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("An account with this email already exists");
        }
        User user = new User();
        user.setEmail(email);
        user.setDisplayName(req.displayName().trim());
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        try {
            user = userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) { // two concurrent registrations
            throw new ConflictException("An account with this email already exists");
        }
        return tokenFor(user);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest req) {
        var user = userRepository.findByEmailIgnoreCase(normalize(req.email()));
        if (user.isEmpty()) {
            passwordEncoder.matches(req.password(), dummyHash());
            throw new BadCredentialsException("bad credentials");
        }
        if (!passwordEncoder.matches(req.password(), user.get().getPasswordHash())) {
            throw new BadCredentialsException("bad credentials");
        }
        return tokenFor(user.get());
    }

    @Transactional(readOnly = true)
    public UserDto me(Long userId) {
        return userRepository.findById(userId)
                .map(userMapper::toDto)
                .orElseThrow(() -> new NotFoundException("User", userId));
    }

    private AuthResponse tokenFor(User user) {
        JwtService.IssuedToken token = jwtService.issue(user.getId(), user.getEmail());
        return new AuthResponse(token.token(), token.expiresAt(), userMapper.toDto(user));
    }

    private static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private synchronized String dummyHash() {
        if (dummyHash == null) {
            dummyHash = passwordEncoder.encode("timing-equalizer-" + System.nanoTime());
        }
        return dummyHash;
    }
}
