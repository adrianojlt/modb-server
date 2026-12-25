package pt.adrianojlt.modb.auth.security;

import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OpaqueTokenServiceTest {

    private static final Pattern USER_CODE_PATTERN =
            Pattern.compile("^[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{3}-[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{3}$");

    private final OpaqueTokenService tokenService = new OpaqueTokenService();

    @Test
    void sha256HexIsDeterministic64CharLowercaseHex() {
        String first = tokenService.sha256Hex("sample-token");
        String second = tokenService.sha256Hex("sample-token");

        assertThat(first).isEqualTo(second);
        assertThat(first).matches("^[0-9a-f]{64}$");
    }

    @Test
    void generateOpaqueTokenProducesUniqueHighEntropyValues() {
        String first = tokenService.generateOpaqueToken();
        String second = tokenService.generateOpaqueToken();

        assertThat(first).hasSizeGreaterThanOrEqualTo(43);
        assertThat(first).isNotEqualTo(second);
    }

    @Test
    void generateUserCodeExcludesAmbiguousCharacters() {
        for (int index = 0; index < 100; index++) {
            String userCode = tokenService.generateUserCode();
            assertThat(USER_CODE_PATTERN.matcher(userCode).matches()).isTrue();
            assertThat(userCode).doesNotContain("0", "O", "1", "I");
        }
    }
}
