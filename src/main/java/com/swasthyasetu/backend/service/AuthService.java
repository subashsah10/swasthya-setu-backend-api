package com.swasthyasetu.backend.service;

import com.swasthyasetu.backend.NgoUserEntity;
import com.swasthyasetu.backend.repository.NgoUserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.Optional;
import java.util.Set;

@Service
public class AuthService {

    private static final int PASSWORD_ITERATIONS = 210_000;
    private static final int PASSWORD_KEY_LENGTH = 256;
    private static final int SALT_LENGTH = 16;
    private static final long TOKEN_LIFETIME_SECONDS = 24 * 60 * 60;
    private static final String PASSWORD_ALGORITHM = "pbkdf2-sha256";

    private final NgoUserRepository ngoUserRepository;
    private final byte[] tokenSecret;
    private final SecureRandom secureRandom = new SecureRandom();

    public AuthService(
            NgoUserRepository ngoUserRepository,
            @Value("${app.auth.token-secret:}") String tokenSecret
    ) {
        if (tokenSecret == null || tokenSecret.isBlank()
                || tokenSecret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException(
                    "NGO_AUTH_SECRET must contain at least 32 UTF-8 bytes"
            );
        }
        this.ngoUserRepository = ngoUserRepository;
        this.tokenSecret = tokenSecret.getBytes(StandardCharsets.UTF_8);
    }

    public Optional<LoginResult> authenticate(String email, String password) {
        if (email == null || password == null) {
            return Optional.empty();
        }

        return ngoUserRepository.findByEmailIgnoreCase(email.trim())
                .filter(user -> !Boolean.FALSE.equals(user.getActive()))
                .filter(user -> verifyPassword(password, user.getPasswordHash()))
                .map(user -> new LoginResult(
                        createToken(user.getEmail(), user.getRole()),
                        user.getEmail(),
                        user.getOrganizationName(),
                        user.getRole()
                ));
    }

    public PasswordChangeResult changePassword(
            String email,
            String currentPassword,
            String newPassword
    ) {
        if (email == null || currentPassword == null || newPassword == null) {
            return PasswordChangeResult.INVALID_CURRENT_PASSWORD;
        }
        Optional<NgoUserEntity> user = ngoUserRepository.findByEmailIgnoreCase(email.trim());
        if (user.isEmpty() || !verifyPassword(currentPassword, user.get().getPasswordHash())) {
            return PasswordChangeResult.INVALID_CURRENT_PASSWORD;
        }
        if (currentPassword.equals(newPassword)) {
            return PasswordChangeResult.SAME_PASSWORD;
        }

        user.get().setPasswordHash(hashPassword(newPassword));
        ngoUserRepository.save(user.get());
        // Tokens are stateless and remain valid until their normal expiration.
        return PasswordChangeResult.UPDATED;
    }

    public String hashPassword(String password) {
        if (password == null) {
            throw new IllegalArgumentException("Password cannot be null");
        }

        byte[] salt = new byte[SALT_LENGTH];
        secureRandom.nextBytes(salt);
        byte[] hash = derivePasswordHash(password, salt, PASSWORD_ITERATIONS);
        return PASSWORD_ALGORITHM + "$" + PASSWORD_ITERATIONS + "$"
                + encode(salt) + "$" + encode(hash);
    }

    public boolean matchesPassword(String password, String encodedHash) {
        return password != null && verifyPassword(password, encodedHash);
    }

    public boolean isValidBearerToken(String authorizationHeader) {
        return validateTokenAndGetClaims(authorizationHeader) != null;
    }

    public TokenClaims validateTokenAndGetClaims(String authorizationHeader) {
        if (authorizationHeader == null) {
            return null;
        }

        String header = authorizationHeader.trim();
        if (header.length() <= 7 || !header.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return null;
        }
        return parseAndValidateToken(header.substring(7).trim());
    }

    public boolean requireRole(String authorizationHeader, Set<String> allowedRoles) {
        TokenClaims claims = validateTokenAndGetClaims(authorizationHeader);
        return claims != null && allowedRoles.contains(claims.role());
    }

    private boolean verifyPassword(String password, String encodedHash) {
        if (encodedHash == null) {
            return false;
        }

        String[] parts = encodedHash.split("\\$", -1);
        if (parts.length != 4 || !PASSWORD_ALGORITHM.equals(parts[0])) {
            return false;
        }

        final int iterations;
        try {
            iterations = Integer.parseInt(parts[1]);
        } catch (NumberFormatException exception) {
            return false;
        }
        if (iterations < 100_000 || iterations > 1_000_000) {
            return false;
        }

        final byte[] salt;
        final byte[] expectedHash;
        try {
            salt = decode(parts[2]);
            expectedHash = decode(parts[3]);
        } catch (IllegalArgumentException exception) {
            return false;
        }
        if (salt.length < SALT_LENGTH || expectedHash.length != PASSWORD_KEY_LENGTH / 8) {
            return false;
        }

        byte[] actualHash = derivePasswordHash(password, salt, iterations);
        return MessageDigest.isEqual(expectedHash, actualHash);
    }

    private byte[] derivePasswordHash(String password, byte[] salt, int iterations) {
        char[] passwordChars = password.toCharArray();
        PBEKeySpec keySpec = new PBEKeySpec(
                passwordChars,
                salt,
                iterations,
                PASSWORD_KEY_LENGTH
        );
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(keySpec)
                    .getEncoded();
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Unable to hash NGO password", exception);
        } finally {
            keySpec.clearPassword();
            Arrays.fill(passwordChars, '\0');
        }
    }

    private String createToken(String email, String role) {
        long expiresAt = Instant.now().getEpochSecond() + TOKEN_LIFETIME_SECONDS;
        String signingInput = "v2."
                + encode(email.getBytes(StandardCharsets.UTF_8))
                + "." + encode(role.getBytes(StandardCharsets.UTF_8))
                + "." + expiresAt;
        return signingInput + "." + encode(sign(signingInput));
    }

    private TokenClaims parseAndValidateToken(String token) {
        String[] parts = token.split("\\.", -1);
        if ("v1".equals(parts[0]) && parts.length == 4) {
            return validateTokenParts(parts[1], "NGO", parts[2], parts[3], "v1");
        }
        if ("v2".equals(parts[0]) && parts.length == 5) {
            final String role;
            try {
                role = new String(decode(parts[2]), StandardCharsets.UTF_8);
            } catch (IllegalArgumentException exception) {
                return null;
            }
            if (!"NGO".equals(role) && !"ADMIN".equals(role)) {
                return null;
            }
            return validateTokenParts(parts[1], role, parts[3], parts[4], "v2");
        }
        return null;
    }

    private TokenClaims validateTokenParts(
            String encodedEmail,
            String role,
            String expiration,
            String encodedSignature,
            String version
    ) {
        final long expiresAt;
        final byte[] providedSignature;
        final byte[] emailBytes;
        try {
            expiresAt = Long.parseLong(expiration);
            providedSignature = decode(encodedSignature);
            emailBytes = decode(encodedEmail);
        } catch (IllegalArgumentException exception) {
            return null;
        }
        if (expiresAt <= Instant.now().getEpochSecond() || emailBytes.length == 0) {
            return null;
        }

        String signingInput = version + "." + encodedEmail + "."
                + (version.equals("v2")
                ? encode(role.getBytes(StandardCharsets.UTF_8)) + "."
                : "")
                + expiration;
        if (!MessageDigest.isEqual(providedSignature, sign(signingInput))) {
            return null;
        }

        String email = new String(emailBytes, StandardCharsets.UTF_8);
        if (email.isBlank()) {
            return null;
        }
        return new TokenClaims(email, role);
    }

    private byte[] sign(String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(tokenSecret, "HmacSHA256"));
            return mac.doFinal(value.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Unable to sign NGO bearer token", exception);
        }
    }

    private String encode(byte[] value) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value);
    }

    private byte[] decode(String value) {
        return Base64.getUrlDecoder().decode(value);
    }

    public record LoginResult(
            String token,
            String email,
            String organizationName,
            String role
    ) {}

    public record TokenClaims(String email, String role) {}

    public enum PasswordChangeResult {
        UPDATED,
        INVALID_CURRENT_PASSWORD,
        SAME_PASSWORD
    }
}
