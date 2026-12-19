package l1c.service;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import l1c.CommandBuilder;

/**
 * «Чистая» логика разбора строки команды запуска 1С:Предприятие.
 * Не зависит от JavaFX и UI-состояния, поэтому пригодна для unit-тестов.
 */
public final class CommandParser {

    private CommandParser() {
    }

    /**
     * Параметры командной строки 1С, после которых идёт значение.
     * Значения пропускаются при разборе, чтобы имя базы, совпадающее
     * с DESIGNER/ENTERPRISE, не было принято за режим запуска.
     */
    public static final Set<String> MODE_VALUE_PARAMS = new HashSet<>(
            Arrays.asList("/IBCONNECTIONSTRING", "/IBNAME", "/N", "/P", "/EXECUTE",
                    "/DRID", "/L", "/S", "/AP", "/OUT", "/DEBUG", "/FRATESTER"));

    /**
     * Определяет режим запуска по содержимому строки команды,
     * а не по выбранным RadioButton-ам. Это гарантирует, что режим
     * соответствует именно той команде, которая будет запущена
     * (строка могла быть сформирована ранее или отредактирована вручную).
     *
     * @param command полная строка команды из поля вывода
     * @return человекочитаемое название режима, либо "" если распознать не удалось
     */
    public static String getRunModeFromCommand(String command) {
        if (command == null || command.trim().isEmpty())
            return "";

        List<String> args = CommandBuilder.parse(command);
        String mode = "";
        boolean runOrdinary = false;
        boolean runManaged = false;
        boolean updateCfg = false;

        // args.get(0) — путь к 1cestart.exe, режим ищется после него
        for (int i = 1; i < args.size(); i++) {
            String token = args.get(i).toUpperCase();
            if (MODE_VALUE_PARAMS.contains(token)) {
                i++; // пропускаем значение параметра
                continue;
            }
            if (token.equals("DESIGNER"))
                mode = "DESIGNER";
            else if (token.equals("ENTERPRISE"))
                mode = "ENTERPRISE";
            else if (token.startsWith("/RUNMODEORDINARYAPPLICATION"))
                runOrdinary = true;
            else if (token.startsWith("/RUNMODEMANAGEDAPPLICATION"))
                runManaged = true;
            else if (token.startsWith("/UPDATEDBCFG"))
                updateCfg = true;
        }

        if (updateCfg)
            return "Обновление конфигурации";
        if ("DESIGNER".equals(mode))
            return "Конфигуратор";
        if ("ENTERPRISE".equals(mode)) {
            if (runOrdinary)
                return "Толстый клиент (Обычное)";
            if (runManaged)
                return "Толстый клиент (Управляемое)";
            return "Тонкий клиент";
        }
        return "";
    }

    /**
     * Извлекает адрес базы из строки команды запуска.
     * Ищет параметры /IBConnectionString, /F, /S, /IBName.
     */
    public static String extractBaseFromCommand(String command) {
        if (command == null || command.trim().isEmpty())
            return "";

        // /IBConnectionString "Srvr=""server"";Ref=""base"""
        String conn = extractQuotedAfter(command, "/IBConnectionString");
        if (conn != null)
            return conn;

        // /F "каталог"
        String f = extractQuotedAfter(command, "/F");
        if (f != null)
            return "/F " + CommandBuilder.quoted(f);

        // /S "сервер\база"
        String s = extractQuotedAfter(command, "/S");
        if (s != null)
            return "/S " + CommandBuilder.quoted(s);

        // /IBName "ИмяБазы"
        String ibName = extractQuotedAfter(command, "/IBName");
        if (ibName != null)
            return ibName;

        return "";
    }

    /**
     * Извлекает значение параметра в кавычках из строки команды.
     * Поддерживает экранирование кавычек через "" (двойная кавычка внутри строки).
     *
     * @return значение без внешних кавычек (с восстановленными ""), или null если параметр не найден
     */
    public static String extractQuotedAfter(String command, String param) {
        String lower = command.toLowerCase(Locale.ROOT);
        String paramLower = param.toLowerCase(Locale.ROOT);
        int idx = 0;
        while (true) {
            int pos = lower.indexOf(paramLower, idx);
            if (pos < 0)
                return null;
            // Проверяем, что это целый параметр (перед ним пробел или начало строки)
            if (pos == 0 || Character.isWhitespace(command.charAt(pos - 1))) {
                int after = pos + param.length();
                // Пропускаем пробелы
                while (after < command.length() && Character.isWhitespace(command.charAt(after)))
                    after++;
                if (after < command.length() && command.charAt(after) == '"') {
                    int i = after + 1;
                    StringBuilder val = new StringBuilder();
                    while (i < command.length()) {
                        char c = command.charAt(i);
                        if (c == '"') {
                            if (i + 1 < command.length() && command.charAt(i + 1) == '"') {
                                val.append('"');
                                i += 2;
                            } else {
                                return val.toString();
                            }
                        } else {
                            val.append(c);
                            i++;
                        }
                    }
                    return val.toString();
                }
            }
            idx = pos + 1;
        }
    }
}
