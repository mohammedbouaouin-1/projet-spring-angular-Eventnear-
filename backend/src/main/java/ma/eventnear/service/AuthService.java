package ma.eventnear.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ma.eventnear.domain.entity.PasswordResetToken;
import ma.eventnear.domain.entity.User;
import ma.eventnear.domain.enums.UserRole;
import ma.eventnear.dto.auth.AccountDtos.ChangePasswordRequest;
import ma.eventnear.dto.auth.AccountDtos.ForgotPasswordRequest;
import ma.eventnear.dto.auth.AccountDtos.ResetPasswordRequest;
import ma.eventnear.dto.auth.AccountDtos.UpdateProfileRequest;
import ma.eventnear.dto.auth.AuthResponse;
import ma.eventnear.dto.auth.LoginRequest;
import ma.eventnear.dto.auth.RegisterRequest;
import ma.eventnear.dto.auth.UserResponse;
import ma.eventnear.exception.ApiException;
import ma.eventnear.repository.PasswordResetTokenRepository;
import ma.eventnear.repository.UserRepository;
import ma.eventnear.security.JwtService;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static ma.eventnear.service.ServiceSupport.trimOrNull;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final ServiceSupport serviceSupport;
    private final PasswordResetTokenRepository resetTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (request.role() == UserRole.ADMIN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "L'inscription publique en tant qu'administrateur est interdite");
        }

        String normalizedEmail = request.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ApiException(HttpStatus.CONFLICT, "Un compte existe déjà avec cet email");
        }

        User user = User.builder()
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(request.password()))
                .firstName(request.firstName().trim())
                .lastName(request.lastName().trim())
                .phone(trimOrNull(request.phone()))
                .role(request.role())
                .active(true)
                .build();

        User saved = userRepository.save(user);
        String token = jwtService.generateToken(saved);
        return AuthResponse.of(token, jwtService.getExpirationMs(), UserResponse.from(saved));
    }

    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(normalizedEmail, request.password())
        );

        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Identifiants invalides"));

        String token = jwtService.generateToken(user);
        return AuthResponse.of(token, jwtService.getExpirationMs(), UserResponse.from(user));
    }

    public UserResponse getCurrentUser(String email) {
        return UserResponse.from(serviceSupport.requireUser(email));
    }

    @Transactional
    public UserResponse updateProfile(String email, UpdateProfileRequest request) {
        User user = serviceSupport.requireUser(email);
        user.setFirstName(request.firstName().trim());
        user.setLastName(request.lastName().trim());
        user.setPhone(trimOrNull(request.phone()));
        return UserResponse.from(userRepository.save(user));
    }

    @Transactional
    public void changePassword(String email, ChangePasswordRequest request) {
        User user = serviceSupport.requireUser(email);
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Le mot de passe actuel est incorrect");
        }

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
    }

    @Transactional
    public void requestPasswordReset(ForgotPasswordRequest request) {
        Optional<User> optionalUser = userRepository.findByEmailIgnoreCase(request.email().trim());
        if (optionalUser.isEmpty()) {
            return;
        }

        User user = optionalUser.get();
        if (!Boolean.TRUE.equals(user.getActive())) {
            return;
        }

        Instant now = Instant.now();
        List<PasswordResetToken> previousTokens = resetTokenRepository.findByUserIdAndUsedAtIsNull(user.getId());
        for (PasswordResetToken existing : previousTokens) {
            existing.setUsedAt(now);
        }

        String rawToken = UUID.randomUUID().toString().replace("-", "");
        resetTokenRepository.save(PasswordResetToken.builder()
                .user(user)
                .tokenHash(sha256(rawToken))
                .expiresAt(now.plus(30, ChronoUnit.MINUTES))
                .build());
        log.debug("Token de réinitialisation généré pour {} (expiration 30 min)", user.getEmail());
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        PasswordResetToken resetToken = resetTokenRepository.findByTokenHash(sha256(request.token().trim()))
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Code de réinitialisation invalide"));

        if (resetToken.getUsedAt() != null || resetToken.getExpiresAt().isBefore(Instant.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Ce code de réinitialisation a expiré ou a déjà été utilisé");
        }

        User user = resetToken.getUser();
        if (!Boolean.TRUE.equals(user.getActive())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Compte désactivé");
        }

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);

        resetToken.setUsedAt(Instant.now());
        resetTokenRepository.save(resetToken);
    }

    private String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : hash) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
