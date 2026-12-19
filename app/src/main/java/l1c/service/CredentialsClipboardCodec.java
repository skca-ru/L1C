package l1c.service;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import l1c.UserCredentials;

/**
 * Кодирование/декодирование учётных данных для системного буфера обмена.
 * Не зависит от JavaFX и UI-состояния, поэтому пригодна для unit-тестов.
 */
public final class CredentialsClipboardCodec {

    private CredentialsClipboardCodec() {
    }

    public static final String CREDENTIALS_CLIPBOARD_PREFIX = "L1C_CREDENTIALS_V1:";

    /**
     * Сериализует учётные данные в строку для буфера обмена:
     * префикс + Base64(имя) + ":" + Base64(пароль) в UTF-8.
     */
    public static String serializeCredentials(UserCredentials credentials) {
        Base64.Encoder encoder = Base64.getEncoder();
        return CREDENTIALS_CLIPBOARD_PREFIX
                + encoder.encodeToString(credentials.getUsername().getBytes(StandardCharsets.UTF_8))
                + ":"
                + encoder.encodeToString(credentials.getPassword().getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Восстанавливает учётные данные из строки буфера обмена.
     * Возвращает null, если строка не похожа на данные, скопированные из программы,
     * повреждена или имя пользователя пустое.
     */
    public static UserCredentials deserializeCredentials(String clipboardText) {
        if (clipboardText == null || !clipboardText.startsWith(CREDENTIALS_CLIPBOARD_PREFIX)) {
            return null;
        }

        String[] parts = clipboardText.substring(CREDENTIALS_CLIPBOARD_PREFIX.length()).split(":", -1);
        if (parts.length != 2) {
            return null;
        }

        try {
            Base64.Decoder decoder = Base64.getDecoder();
            String username = new String(decoder.decode(parts[0]), StandardCharsets.UTF_8);
            String password = new String(decoder.decode(parts[1]), StandardCharsets.UTF_8);
            return username.isEmpty() ? null : new UserCredentials(username, password);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
