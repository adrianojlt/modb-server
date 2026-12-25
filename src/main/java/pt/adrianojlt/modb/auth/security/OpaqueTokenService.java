package pt.adrianojlt.modb.auth.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

import org.springframework.stereotype.Component;

@Component
public class OpaqueTokenService {

    private static final int TOKEN_BYTE_LENGTH = 32;
    private static final int USER_CODE_SEGMENT_LENGTH = 3;
    private static final String HASH_ALGORITHM = "SHA-256";
    private static final String USER_CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private final SecureRandom secureRandom;

    public OpaqueTokenService() {
        this.secureRandom = new SecureRandom();
    }

    public String generateOpaqueToken() {
        byte[] bytes = new byte[TOKEN_BYTE_LENGTH];
        secureRandom.nextBytes(bytes);

        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public String sha256Hex(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance(HASH_ALGORITHM);
            byte[] hash = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));

            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm is unavailable", ex);
        }
    }

    public String generateUserCode() {
        StringBuilder builder = new StringBuilder(USER_CODE_SEGMENT_LENGTH * 2 + 1);

        for (int index = 0; index < USER_CODE_SEGMENT_LENGTH * 2; index++) {
            if (index == USER_CODE_SEGMENT_LENGTH) {
                builder.append('-');
            }

            int charIndex = secureRandom.nextInt(USER_CODE_ALPHABET.length());
            builder.append(USER_CODE_ALPHABET.charAt(charIndex));
        }

        return builder.toString();
    }
}
