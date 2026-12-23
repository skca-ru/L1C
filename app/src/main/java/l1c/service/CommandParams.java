package l1c.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import l1c.CommandBuilder;

/**
 * «Чистая» логика извлечения значимых параметров из строки команды запуска 1С.
 *
 * <p>Класс не зависит от JavaFX и UI-состояния, поэтому пригоден для unit-тестов.
 * Он решает три задачи нового вида истории команд:
 * <ul>
 *   <li>{@link #extractBaseName(String)} — человекочитаемое имя базы;</li>
 *   <li>{@link #extractChips(String)} — компактные «чипы» значимых параметров
 *       (пароль {@code /P} всегда маскируется);</li>
 *   <li>{@link #diffChipKeys(String, String)} — набор параметров, отличающих
 *       две команды друг от друга (для подсветки отличий).</li>
 * </ul>
 *
 * <p>Пароль {@code /P} никогда не попадает в чипы и в {@link #maskPassword(String)}.
 */
public final class CommandParams {

    /** Замена значения пароля — пароль никогда не показывается. */
    public static final String PASSWORD_MASK = "•••";

    /**
     * Параметры со значением, которые показываются как чип {@code «ключ значение»}.
     * Ключ — в верхнем регистре для поиска, значение — каноническая подпись.
     */
    private static final Map<String, String> VALUE_PARAMS = new LinkedHashMap<>();
    /**
     * Параметры-флаги (без значения), показываемые как чип из одного ключа.
     */
    private static final Map<String, String> FLAG_PARAMS = new LinkedHashMap<>();

    static {
        // Значимые параметры со значением (порядок сохраняется при выводе)
        VALUE_PARAMS.put("/N", "/N");
        VALUE_PARAMS.put("/P", "/P");
        VALUE_PARAMS.put("/L", "/L");
        VALUE_PARAMS.put("/APPARCH", "/AppArch");
        VALUE_PARAMS.put("/C", "/C");
        VALUE_PARAMS.put("/EXECUTE", "/Execute");
        VALUE_PARAMS.put("/OUT", "/Out");
        VALUE_PARAMS.put("/UC", "/UC");

        // Значимые параметры-флаги
        FLAG_PARAMS.put("/DEBUG", "/Debug");
        FLAG_PARAMS.put("/CLEARCACHE", "/ClearCache");
        FLAG_PARAMS.put("/UPDATEDBCFG", "/UpdateDBCfg");
        FLAG_PARAMS.put("/RUNMODEORDINARYAPPLICATION", "/RunModeOrdinaryApplication");
        FLAG_PARAMS.put("/RUNMODEMANAGEDAPPLICATION", "/RunModeManagedApplication");
        FLAG_PARAMS.put("/RUNMODEMANAGEDSERVER", "/RunModeManagedServer");
        FLAG_PARAMS.put("/DISABLESTARTUPMESSAGES", "/DisableStartupMessages");
        FLAG_PARAMS.put("/DISABLEUSERSYNCHRONIZATION", "/DisableUserSynchronization");
    }

    /** Параметры, значение которых маскируется (пароль и код разблокировки). */
    private static final Set<String> SECRET_PARAMS = Set.of("/P", "/UC");

    /** Шаблон параметра {@code /P "..."} — используется для маскирования пароля в строке. */
    private static final Pattern PASSWORD_PATTERN =
            Pattern.compile("(?i)(/P\\s+)\"(?:[^\"]|\"\")*\"");

    private CommandParams() {
        // Утилитный класс — инстанцирование запрещено
    }

    /**
     * Чип параметра команды запуска.
     *
     * @param key      канонический ключ (например {@code /L}, {@code -attach});
     *                 используется для сравнения записей между собой
     * @param value    отображаемое значение (для секретов — {@link #PASSWORD_MASK});
     *                 пусто для параметров-флагов
     * @param password признак секрета: чип рисуется приглушённо
     */
    public record ParamChip(String key, String value, boolean password) {

        /** Текст чипа: {@code «/L ru»} или просто {@code «/ClearCache»}. */
        public String display() {
            return value == null || value.isEmpty() ? key : key + " " + value;
        }
    }

    /**
     * Извлекает имя базы из строки команды запуска.
     * Для серверной базы ({@code Srvr="...";Ref="..."}) возвращает {@code Ref},
     * для файловой — последний сегмент каталога, для {@code /S} — имя базы,
     * для {@code /IBName} — имя базы.
     *
     * @param command строка команды запуска
     * @return человекочитаемое имя базы или пустая строка, если распознать не удалось
     */
    public static String extractBaseName(String command) {
        if (command == null || command.trim().isEmpty())
            return "";

        // Серверная или файловая база, заданная строкой подключения
        String conn = CommandParser.extractQuotedAfter(command, "/IBConnectionString");
        if (conn != null && !conn.isEmpty()) {
            String ref = valueByKey(conn, "Ref");
            if (ref != null && !ref.isEmpty())
                return ref;
            String file = valueByKey(conn, "File");
            if (file != null && !file.isEmpty())
                return lastSegment(file);
            String srvr = valueByKey(conn, "Srvr");
            if (srvr != null && !srvr.isEmpty())
                return srvr;
            return conn;
        }

        // Файловая база: /F "каталог"
        String file = CommandParser.extractQuotedAfter(command, "/F");
        if (file != null && !file.isEmpty())
            return lastSegment(file);

        // Серверная база: /S "сервер\база"
        String server = CommandParser.extractQuotedAfter(command, "/S");
        if (server != null && !server.isEmpty()) {
            int slash = server.indexOf('\\');
            return slash >= 0 && slash + 1 < server.length() ? server.substring(slash + 1) : server;
        }

        // Имя базы: /IBName "ИмяБазы"
        String ibName = CommandParser.extractQuotedAfter(command, "/IBName");
        if (ibName != null && !ibName.isEmpty())
            return ibName;

        return "";
    }

    /**
     * Извлекает значимые параметры команды в виде чипов.
     *
     * <p>Адрес базы ({@code /IBConnectionString}, {@code /S}, {@code /F}, {@code /IBName})
     * и режим запуска ({@code DESIGNER}/{@code ENTERPRISE}) в чипы не попадают —
     * они показываются отдельными элементами строки. Пароль {@code /P}
     * и код {@code /UC} маскируются.
     *
     * @param command строка команды запуска
     * @return список чипов в порядке следования параметров; пустой список, если нет значимых
     */
    public static List<ParamChip> extractChips(String command) {
        List<ParamChip> chips = new ArrayList<>();
        if (command == null || command.trim().isEmpty())
            return chips;

        List<String> args = CommandBuilder.parse(command);
        // args.get(0) — путь к 1cestart.exe, значимые параметры идут после него
        for (int i = 1; i < args.size(); i++) {
            String token = args.get(i);
            String upper = token.toUpperCase(Locale.ROOT);

            // Режим запуска показывается бейджем, в чипы не дублируется
            if (upper.equals("DESIGNER") || upper.equals("ENTERPRISE"))
                continue;

            if (VALUE_PARAMS.containsKey(upper)) {
                String label = VALUE_PARAMS.get(upper);
                String value = "";
                // Значение берём только если следующий токен не является параметром
                if (i + 1 < args.size() && !looksLikeParam(args.get(i + 1))) {
                    value = args.get(++i);
                }
                boolean secret = SECRET_PARAMS.contains(upper);
                if (secret)
                    value = PASSWORD_MASK;
                chips.add(new ParamChip(label, value, secret));
                continue;
            }

            if (FLAG_PARAMS.containsKey(upper)) {
                chips.add(new ParamChip(FLAG_PARAMS.get(upper), "", false));
                continue;
            }

            // Протокол отладки и прочие штриховые ключи (-attach, -tcp, -http)
            if (token.startsWith("-")) {
                chips.add(new ParamChip(token, "", false));
            }
        }
        return chips;
    }

    /**
     * Возвращает набор ключей параметров, которыми две команды отличаются друг от друга.
     * Сравнение идёт по отображаемому тексту чипа (с учётом маскирования секретов):
     * если у команды параметр отсутствует или его значение иное — ключ попадает в результат.
     *
     * @param commandA первая команда (например, выбранная)
     * @param commandB вторая команда (например, предыдущая выбранная)
     * @return набор ключей отличий; пустой набор, если команды эквивалентны по чипам
     */
    public static Set<String> diffChipKeys(String commandA, String commandB) {
        Map<String, String> a = toDisplayMap(extractChips(commandA));
        Map<String, String> b = toDisplayMap(extractChips(commandB));

        Set<String> diff = new HashSet<>();
        for (String key : a.keySet()) {
            if (!a.get(key).equals(b.get(key)))
                diff.add(key);
        }
        // Параметры, которые есть только во второй команде
        for (String key : b.keySet()) {
            if (!a.containsKey(key))
                diff.add(key);
        }
        return diff;
    }

    /**
     * Описывает отличия двух команд человекочитаемо, в направлении
     * «от предыдущей команды к выбранной».
     *
     * <p>Формат элементов:
     * <ul>
     *   <li>{@code «добавлен /L ru»} — параметр есть только в {@code commandA};</li>
     *   <li>{@code «удалён /L ru»} — параметр есть только в {@code commandB};</li>
     *   <li>{@code «/AppArch x86 → x86_64»} — у параметра изменилось значение.</li>
     * </ul>
     * Секретные значения приходят уже замаскированными, поэтому пароль
     * не попадает ни в один элемент результата.
     *
     * @param commandA выбранная команда (новая)
     * @param commandB команда для сравнения (предыдущая)
     * @return список отличий в порядке параметров; пустой список, если отличий нет
     */
    public static List<String> describeDiff(String commandA, String commandB) {
        List<String> result = new ArrayList<>();
        if (commandA == null || commandB == null)
            return result;

        Map<String, ParamChip> a = toChipMap(extractChips(commandA));
        Map<String, ParamChip> b = toChipMap(extractChips(commandB));

        for (Map.Entry<String, ParamChip> entry : a.entrySet()) {
            String key = entry.getKey();
            ParamChip chipA = entry.getValue();
            ParamChip chipB = b.get(key);
            if (chipB == null) {
                result.add("добавлен " + chipA.display());
            } else if (!chipA.display().equals(chipB.display())) {
                result.add(describeChange(chipB, chipA));
            }
        }
        // Параметры, которые были только в предыдущей команде
        for (Map.Entry<String, ParamChip> entry : b.entrySet()) {
            if (!a.containsKey(entry.getKey())) {
                result.add("удалён " + entry.getValue().display());
            }
        }
        return result;
    }

    /** Описание изменения значения параметра: {@code «/AppArch x86 → x86_64»}. */
    private static String describeChange(ParamChip from, ParamChip to) {
        String key = to.key();
        String fromVal = from.value() == null ? "" : from.value();
        String toVal = to.value() == null ? "" : to.value();
        if (fromVal.isEmpty())
            return key + " → " + toVal;
        if (toVal.isEmpty())
            return key + " " + fromVal + " → —";
        return key + " " + fromVal + " → " + toVal;
    }

    /** Преобразует список чипов в карту «ключ → чип» с сохранением порядка. */
    private static Map<String, ParamChip> toChipMap(List<ParamChip> chips) {
        Map<String, ParamChip> map = new LinkedHashMap<>();
        for (ParamChip chip : chips) {
            map.put(chip.key(), chip);
        }
        return map;
    }

    /**
     * Маскирует пароль {@code /P} в строке команды, чтобы он не попадал
     * в отображаемую полную команду и всплывающие подсказки.
     *
     * @param command строка команды (может содержать {@code /P "секрет"})
     * @return строка с заменённым значением пароля или пустая строка для {@code null}
     */
    public static String maskPassword(String command) {
        if (command == null)
            return "";
        return PASSWORD_PATTERN.matcher(command).replaceAll("$1\"" + PASSWORD_MASK + "\"");
    }

    /** Токен похож на параметр командной строки, а не на значение. */
    private static boolean looksLikeParam(String token) {
        return token.startsWith("/") || token.startsWith("-");
    }

    /** Преобразует список чипов в карту «ключ → отображаемый текст». */
    private static Map<String, String> toDisplayMap(List<ParamChip> chips) {
        Map<String, String> map = new LinkedHashMap<>();
        for (ParamChip chip : chips) {
            map.put(chip.key(), chip.display());
        }
        return map;
    }

    /** Последний сегмент пути (имя папки базы), без файла {@code 1cv8.1cd}. */
    private static String lastSegment(String path) {
        String p = path.replace('/', '\\');
        int dotCd = p.toLowerCase(Locale.ROOT).lastIndexOf("1cv8.1cd");
        if (dotCd >= 0) {
            p = p.substring(0, dotCd);
        }
        while (p.endsWith("\\")) {
            p = p.substring(0, p.length() - 1);
        }
        int idx = p.lastIndexOf('\\');
        return idx >= 0 ? p.substring(idx + 1) : p;
    }

    /** Извлекает значение {@code key="value"} из строки подключения (без учёта регистра). */
    private static String valueByKey(String connStr, String key) {
        if (connStr == null)
            return null;
        String lower = connStr.toLowerCase(Locale.ROOT);
        String search = key.toLowerCase(Locale.ROOT) + "=";
        int idx = lower.indexOf(search);
        if (idx < 0)
            return null;
        String rest = connStr.substring(idx + search.length());
        if (rest.startsWith("\"")) {
            int end = rest.indexOf('"', 1);
            return end > 0 ? rest.substring(1, end) : null;
        }
        int end = rest.indexOf(';');
        return (end > 0 ? rest.substring(0, end) : rest).trim();
    }
}
