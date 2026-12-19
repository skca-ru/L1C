package l1c.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Тесты разбора строки команды запуска 1С:Предприятие.
 */
class CommandParserTest {

    private static final String EXE = "\"C:\\Program Files\\1cv8\\common\\1cestart.exe\"";

    @Test
    @DisplayName("Пустая и null-команда не распознаются")
    void emptyCommand() {
        assertEquals("", CommandParser.getRunModeFromCommand(null));
        assertEquals("", CommandParser.getRunModeFromCommand(""));
        assertEquals("", CommandParser.getRunModeFromCommand("   "));
        assertEquals("", CommandParser.extractBaseFromCommand(null));
        assertEquals("", CommandParser.extractBaseFromCommand("  "));
    }

    @Test
    @DisplayName("Режим Конфигуратор")
    void designerMode() {
        String cmd = EXE + " DESIGNER /IBConnectionString \"File=\"\"C:\\Base\"\"\"";
        assertEquals("Конфигуратор", CommandParser.getRunModeFromCommand(cmd));
    }

    @Test
    @DisplayName("Режим Тонкий клиент")
    void thinClientMode() {
        String cmd = EXE + " ENTERPRISE /IBConnectionString \"File=\"\"C:\\Base\"\"\"";
        assertEquals("Тонкий клиент", CommandParser.getRunModeFromCommand(cmd));
    }

    @Test
    @DisplayName("Режим Толстый клиент (Управляемое)")
    void thickManagedMode() {
        String cmd = EXE + " ENTERPRISE /RunModeManagedApplication /IBConnectionString \"File=\"\"C:\\Base\"\"\"";
        assertEquals("Толстый клиент (Управляемое)", CommandParser.getRunModeFromCommand(cmd));
    }

    @Test
    @DisplayName("Режим Толстый клиент (Обычное)")
    void thickOrdinaryMode() {
        String cmd = EXE + " ENTERPRISE /RunModeOrdinaryApplication /IBConnectionString \"File=\"\"C:\\Base\"\"\"";
        assertEquals("Толстый клиент (Обычное)", CommandParser.getRunModeFromCommand(cmd));
    }

    @Test
    @DisplayName("Обновление конфигурации имеет приоритет")
    void updateConfigMode() {
        String cmd = EXE + " DESIGNER /UpdateDBCfg /IBConnectionString \"File=\"\"C:\\Base\"\"\"";
        assertEquals("Обновление конфигурации", CommandParser.getRunModeFromCommand(cmd));
    }

    @Test
    @DisplayName("Имя базы DESIGNER после /IBName не принимается за режим")
    void designerAsBaseName() {
        String cmd = EXE + " /IBName \"DESIGNER\" /N \"Админ\"";
        assertEquals("", CommandParser.getRunModeFromCommand(cmd));
    }

    @Test
    @DisplayName("Имя базы ENTERPRISE после /IBName не принимается за режим")
    void enterpriseAsBaseName() {
        String cmd = EXE + " /IBName \"ENTERPRISE\"";
        assertEquals("", CommandParser.getRunModeFromCommand(cmd));
    }

    @Test
    @DisplayName("Значение /N и /P не путается с режимом")
    void credentialsValuesSkipped() {
        String cmd = EXE + " ENTERPRISE /N \"DESIGNER\" /P \"ENTERPRISE\"";
        assertEquals("Тонкий клиент", CommandParser.getRunModeFromCommand(cmd));
    }

    @Test
    @DisplayName("Извлечение базы из /IBConnectionString")
    void extractConnectionString() {
        String cmd = EXE + " ENTERPRISE /IBConnectionString \"Srvr=\"\"server\"\";Ref=\"\"base\"\";\"";
        assertEquals("Srvr=\"server\";Ref=\"base\";", CommandParser.extractBaseFromCommand(cmd));
    }

    @Test
    @DisplayName("Извлечение базы из /F")
    void extractFileBase() {
        String cmd = EXE + " DESIGNER /F \"C:\\Base\"";
        assertEquals("/F \"C:\\Base\"", CommandParser.extractBaseFromCommand(cmd));
    }

    @Test
    @DisplayName("Извлечение базы из /S")
    void extractServerBase() {
        String cmd = EXE + " ENTERPRISE /S \"server\\base\"";
        assertEquals("/S \"server\\base\"", CommandParser.extractBaseFromCommand(cmd));
    }

    @Test
    @DisplayName("Извлечение базы из /IBName")
    void extractIbName() {
        String cmd = EXE + " ENTERPRISE /IBName \"ИмяБазы\"";
        assertEquals("ИмяБазы", CommandParser.extractBaseFromCommand(cmd));
    }

    @Test
    @DisplayName("Приоритет параметров базы: /IBConnectionString раньше /F")
    void extractBasePriority() {
        String cmd = EXE + " ENTERPRISE /IBConnectionString \"Srvr=\"\"s\"\";Ref=\"\"r\"\";\" /F \"C:\\Base\"";
        assertEquals("Srvr=\"s\";Ref=\"r\";", CommandParser.extractBaseFromCommand(cmd));
    }

    @Test
    @DisplayName("extractQuotedAfter: восстановление экранированных кавычек")
    void extractQuotedAfterEscapedQuotes() {
        String cmd = EXE + " /IBConnectionString \"File=\"\"C:\\My Base\"\"\"";
        assertEquals("File=\"C:\\My Base\"", CommandParser.extractQuotedAfter(cmd, "/IBConnectionString"));
    }

    @Test
    @DisplayName("extractQuotedAfter: регистр параметра не важен")
    void extractQuotedAfterCaseInsensitive() {
        String cmd = EXE + " /f \"C:\\Base\"";
        assertEquals("C:\\Base", CommandParser.extractQuotedAfter(cmd, "/F"));
    }

    @Test
    @DisplayName("extractQuotedAfter: null, если параметр не найден или без кавычек")
    void extractQuotedAfterMissing() {
        assertNull(CommandParser.extractQuotedAfter(EXE + " DESIGNER", "/F"));
        assertNull(CommandParser.extractQuotedAfter(EXE + " /F C:\\Base", "/F"));
    }

    @Test
    @DisplayName("extractQuotedAfter: параметр не внутри другого слова")
    void extractQuotedAfterNotSubstring() {
        // /FRATESTER содержит /F, но это другой параметр
        String cmd = EXE + " ENTERPRISE /FRATESTER \"C:\\Base\"";
        assertNull(CommandParser.extractQuotedAfter(cmd, "/F"));
    }
}
