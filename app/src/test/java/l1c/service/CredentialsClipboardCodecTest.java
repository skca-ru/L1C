package l1c.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import l1c.UserCredentials;

/**
 * Тесты сериализации учётных данных для буфера обмена.
 */
class CredentialsClipboardCodecTest {

    @Test
    @DisplayName("Round-trip: имя и пароль с кириллицей")
    void roundTrip() {
        UserCredentials cred = new UserCredentials("Администратор", "секрет");
        String encoded = CredentialsClipboardCodec.serializeCredentials(cred);

        assertTrue(encoded.startsWith(CredentialsClipboardCodec.CREDENTIALS_CLIPBOARD_PREFIX));

        UserCredentials decoded = CredentialsClipboardCodec.deserializeCredentials(encoded);
        assertEquals("Администратор", decoded.getUsername());
        assertEquals("секрет", decoded.getPassword());
    }

    @Test
    @DisplayName("Round-trip: пустой пароль допустим")
    void emptyPassword() {
        UserCredentials cred = new UserCredentials("user", "");
        UserCredentials decoded = CredentialsClipboardCodec.deserializeCredentials(
                CredentialsClipboardCodec.serializeCredentials(cred));
        assertEquals("user", decoded.getUsername());
        assertEquals("", decoded.getPassword());
    }

    @Test
    @DisplayName("Round-trip: пароль с двоеточием не ломает формат")
    void passwordWithColon() {
        UserCredentials cred = new UserCredentials("user", "p:a:s:s");
        UserCredentials decoded = CredentialsClipboardCodec.deserializeCredentials(
                CredentialsClipboardCodec.serializeCredentials(cred));
        assertEquals("user", decoded.getUsername());
        assertEquals("p:a:s:s", decoded.getPassword());
    }

    @Test
    @DisplayName("null и текст без префикса возвращают null")
    void invalidPrefix() {
        assertNull(CredentialsClipboardCodec.deserializeCredentials(null));
        assertNull(CredentialsClipboardCodec.deserializeCredentials("произвольный текст"));
        assertNull(CredentialsClipboardCodec.deserializeCredentials("L1C_CREDENTIALS_V0:user:pwd"));
    }

    @Test
    @DisplayName("Строка без разделителя или с лишним разделителем возвращает null")
    void wrongPartsCount() {
        String prefix = CredentialsClipboardCodec.CREDENTIALS_CLIPBOARD_PREFIX;
        assertNull(CredentialsClipboardCodec.deserializeCredentials(prefix + "dXNlcg=="));
        assertNull(CredentialsClipboardCodec.deserializeCredentials(prefix + "dXNlcg==:cHdk:extra"));
    }

    @Test
    @DisplayName("Повреждённый Base64 возвращает null")
    void brokenBase64() {
        String prefix = CredentialsClipboardCodec.CREDENTIALS_CLIPBOARD_PREFIX;
        assertNull(CredentialsClipboardCodec.deserializeCredentials(prefix + "!!!:??"));
    }

    @Test
    @DisplayName("Пустое имя пользователя возвращает null")
    void emptyUsername() {
        String prefix = CredentialsClipboardCodec.CREDENTIALS_CLIPBOARD_PREFIX;
        // Base64("") = "", Base64("pwd") = "cHdk"
        assertNull(CredentialsClipboardCodec.deserializeCredentials(prefix + ":cHdk"));
    }
}
