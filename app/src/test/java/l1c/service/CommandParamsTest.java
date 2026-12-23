package l1c.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import l1c.service.CommandParams.ParamChip;

/**
 * Тесты разбора значимых параметров команды запуска 1С
 * (чипы, маска пароля, имя базы, отличия между командами).
 */
class CommandParamsTest {

    private static final String EXE = "\"C:\\Program Files\\1cv8\\common\\1cestart.exe\"";

    @Test
    @DisplayName("Имя серверной базы берётся из Ref строки подключения")
    void serverBaseNameFromRef() {
        String cmd = EXE + " ENTERPRISE /IBConnectionString \"Srvr=\"\"srv\"\";Ref=\"\"shoko_ut11_241126_kev_dev\"\";\"";
        assertEquals("shoko_ut11_241126_kev_dev", CommandParams.extractBaseName(cmd));
    }

    @Test
    @DisplayName("Имя файловой базы — последний сегмент каталога")
    void fileBaseNameLastSegment() {
        String cmd = EXE + " DESIGNER /F \"C:\\Bases\\My Base\"";
        assertEquals("My Base", CommandParams.extractBaseName(cmd));
    }

    @Test
    @DisplayName("Имя файловой базы из File= строки подключения без 1cv8.1cd")
    void fileBaseNameFromConnectionString() {
        String cmd = EXE + " ENTERPRISE /IBConnectionString \"File=\"\"C:\\Bases\\Trade\\1cv8.1cd\"\"\"";
        assertEquals("Trade", CommandParams.extractBaseName(cmd));
    }

    @Test
    @DisplayName("Имя базы из /S — часть после обратного слэша")
    void serverBaseNameFromShortAddress() {
        String cmd = EXE + " ENTERPRISE /S \"server\\base\"";
        assertEquals("base", CommandParams.extractBaseName(cmd));
    }

    @Test
    @DisplayName("Имя базы из /IBName")
    void baseNameFromIbName() {
        String cmd = EXE + " ENTERPRISE /IBName \"ИмяБазы\"";
        assertEquals("ИмяБазы", CommandParams.extractBaseName(cmd));
    }

    @Test
    @DisplayName("Пустая команда не даёт имени базы и чипов")
    void emptyCommand() {
        assertEquals("", CommandParams.extractBaseName(null));
        assertEquals("", CommandParams.extractBaseName("   "));
        assertTrue(CommandParams.extractChips(null).isEmpty());
        assertTrue(CommandParams.extractChips("  ").isEmpty());
    }

    @Test
    @DisplayName("Чипы значимых параметров: /N, /L, /AppArch, /Debug -attach -tcp")
    void extractSignificantChips() {
        String cmd = EXE + " ENTERPRISE /IBConnectionString \"Srvr=\"\"s\"\";Ref=\"\"b\"\";\""
                + " /N \"Админ\" /L ru /AppArch x86 /Debug -attach -tcp";
        List<ParamChip> chips = CommandParams.extractChips(cmd);

        assertEquals(List.of("/N Админ", "/L ru", "/AppArch x86", "/Debug", "-attach", "-tcp"),
                chips.stream().map(ParamChip::display).toList());
    }

    @Test
    @DisplayName("Адрес базы и режим запуска в чипы не попадают")
    void baseAndModeNotInChips() {
        String cmd = EXE + " DESIGNER /IBConnectionString \"Srvr=\"\"s\"\";Ref=\"\"b\"\";\" /N \"u\"";
        List<ParamChip> chips = CommandParams.extractChips(cmd);
        assertEquals(List.of("/N u"), chips.stream().map(ParamChip::display).toList());
    }

    @Test
    @DisplayName("Пароль /P маскируется в чипах и не показывается")
    void passwordMaskedInChips() {
        String cmd = EXE + " ENTERPRISE /N \"Админ\" /P \"SuperSecret\"";
        List<ParamChip> chips = CommandParams.extractChips(cmd);

        assertEquals(List.of("/N Админ", "/P " + CommandParams.PASSWORD_MASK),
                chips.stream().map(ParamChip::display).toList());
        assertFalse(chips.stream().anyMatch(c -> c.display().contains("SuperSecret")));
        assertTrue(chips.get(1).password());
    }

    @Test
    @DisplayName("maskPassword прячет пароль, сохраняя остальную команду")
    void maskPasswordInFullCommand() {
        String cmd = EXE + " ENTERPRISE /N \"Админ\" /P \"SuperSecret\" /L ru";
        String masked = CommandParams.maskPassword(cmd);
        assertFalse(masked.contains("SuperSecret"));
        assertTrue(masked.contains("/P \"" + CommandParams.PASSWORD_MASK + "\""));
        assertTrue(masked.contains("/L ru"));
        assertTrue(masked.contains("/N \"Админ\""));
    }

    @Test
    @DisplayName("maskPassword безопасен для null и команды без пароля")
    void maskPasswordSafe() {
        assertEquals("", CommandParams.maskPassword(null));
        String cmd = EXE + " ENTERPRISE /L ru";
        assertEquals(cmd, CommandParams.maskPassword(cmd));
    }

    @Test
    @DisplayName("Отличие двух команд только по /L определяется как /L")
    void diffByLanguageOnly() {
        String base = EXE + " ENTERPRISE /IBConnectionString \"Srvr=\"\"s\"\";Ref=\"\"b\"\";\" /N \"Админ\"";
        String cmdRu = base + " /L ru";
        String cmdEn = base + " /L en";

        Set<String> diff = CommandParams.diffChipKeys(cmdRu, cmdEn);
        assertEquals(Set.of("/L"), diff);
    }

    @Test
    @DisplayName("Отличие по добавленному /AppArch определяется как /AppArch")
    void diffByAddedChip() {
        String base = EXE + " ENTERPRISE /IBConnectionString \"Srvr=\"\"s\"\";Ref=\"\"b\"\";\"";
        String cmd1 = base + " /L ru";
        String cmd2 = base + " /L ru /AppArch x86";

        assertEquals(Set.of("/AppArch"), CommandParams.diffChipKeys(cmd1, cmd2));
    }

    @Test
    @DisplayName("Одинаковые по чипам команды не дают отличий")
    void noDiffForEqualChips() {
        String cmd1 = EXE + " ENTERPRISE /IBConnectionString \"Srvr=\"\"s\"\";Ref=\"\"b\"\";\" /L ru";
        String cmd2 = EXE + " ENTERPRISE /IBConnectionString \"Srvr=\"\"s\"\";Ref=\"\"b\"\";\" /L ru";
        assertTrue(CommandParams.diffChipKeys(cmd1, cmd2).isEmpty());
    }

    @Test
    @DisplayName("Разные пароли не считаются отличием (оба маскированы)")
    void maskedPasswordsEqual() {
        String cmd1 = EXE + " ENTERPRISE /N \"u\" /P \"one\"";
        String cmd2 = EXE + " ENTERPRISE /N \"u\" /P \"two\"";
        assertTrue(CommandParams.diffChipKeys(cmd1, cmd2).isEmpty());
    }

    @Test
    @DisplayName("describeDiff: добавленный параметр")
    void describeDiffAdded() {
        String base = EXE + " ENTERPRISE /IBConnectionString \"Srvr=\"\"s\"\";Ref=\"\"b\"\";\"";
        String prev = base;
        String cur = base + " /L ru";

        assertEquals(List.of("добавлен /L ru"), CommandParams.describeDiff(cur, prev));
    }

    @Test
    @DisplayName("describeDiff: удалённый параметр")
    void describeDiffRemoved() {
        String base = EXE + " ENTERPRISE /IBConnectionString \"Srvr=\"\"s\"\";Ref=\"\"b\"\";\"";
        String prev = base + " /L ru";
        String cur = base;

        assertEquals(List.of("удалён /L ru"), CommandParams.describeDiff(cur, prev));
    }

    @Test
    @DisplayName("describeDiff: смена значения параметра")
    void describeDiffChangedValue() {
        String base = EXE + " ENTERPRISE /IBConnectionString \"Srvr=\"\"s\"\";Ref=\"\"b\"\";\"";
        String prev = base + " /AppArch x86";
        String cur = base + " /AppArch x86_64";

        assertEquals(List.of("/AppArch x86 → x86_64"), CommandParams.describeDiff(cur, prev));
    }

    @Test
    @DisplayName("describeDiff: несколько отличий в одном списке")
    void describeDiffMultiple() {
        String base = EXE + " ENTERPRISE /IBConnectionString \"Srvr=\"\"s\"\";Ref=\"\"b\"\";\"";
        String prev = base + " /AppArch x86";
        String cur = base + " /L ru /AppArch x86_64";

        assertEquals(List.of("добавлен /L ru", "/AppArch x86 → x86_64"),
                CommandParams.describeDiff(cur, prev));
    }

    @Test
    @DisplayName("describeDiff: одинаковые команды — пустой список")
    void describeDiffEqual() {
        String cmd1 = EXE + " ENTERPRISE /IBConnectionString \"Srvr=\"\"s\"\";Ref=\"\"b\"\";\" /L ru";
        String cmd2 = EXE + " ENTERPRISE /IBConnectionString \"Srvr=\"\"s\"\";Ref=\"\"b\"\";\" /L ru";
        assertTrue(CommandParams.describeDiff(cmd1, cmd2).isEmpty());
    }

    @Test
    @DisplayName("describeDiff: пароль не попадает в описание отличий")
    void describeDiffNoPasswordLeak() {
        String cmd1 = EXE + " ENTERPRISE /N \"u\" /P \"one\"";
        String cmd2 = EXE + " ENTERPRISE /N \"u\" /P \"two\"";
        List<String> diff = CommandParams.describeDiff(cmd1, cmd2);

        assertTrue(diff.isEmpty());
        assertFalse(diff.stream().anyMatch(s -> s.contains("one") || s.contains("two")));
    }
}
