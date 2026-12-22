package l1c.service;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import l1c.CommandBuilder;

/**
 * Запуск команд строки запуска 1С:Предприятие как дочерних процессов.
 * <p>
 * Не зависит от JavaFX и UI-состояния, поэтому пригодна для unit-тестов.
 * Логика перенесена из {@code RunYBase.runCommand()} и
 * {@code CommandBuilder.toProcessCommand()} (Этап 2 рефакторинга).
 */
public final class ProcessRunner {

    /** true, если ОС Windows — определяет способ запуска собранной команды. */
    public static final boolean IS_WINDOWS = System.getProperty("os.name", "")
            .toLowerCase(Locale.ROOT).contains("win");

    /** Сколько секунд ждать завершения процесса перед признанием его фоновым. */
    public static final int WAIT_TIMEOUT_SECONDS = 3;

    /** Кавычка для обрамления команды, отдаваемой cmd.exe целиком. */
    private static final String QUOTE = "\"";

    private ProcessRunner() {
    }

    /**
     * Результат запуска команды: завершился ли процесс за отведённое время,
     * код его завершения и накопленный вывод (stdout + stderr).
     */
    public static final class RunResult {
        private final boolean finished;
        private final int exitCode;
        private final String output;

        RunResult(boolean finished, int exitCode, String output) {
            this.finished = finished;
            this.exitCode = exitCode;
            this.output = output;
        }

        /** true, если процесс завершился за {@link #WAIT_TIMEOUT_SECONDS}. */
        public boolean isFinished() {
            return finished;
        }

        /** Код завершения процесса (0 — успех); актуален только при {@link #isFinished()}. */
        public int getExitCode() {
            return exitCode;
        }

        /** Накопленный вывод процесса без завершающих переводов строк. */
        public String getOutput() {
            return output;
        }
    }

    /**
     * Аргументы для {@link ProcessBuilder}, которые запускают команду ровно так же,
     * как её запуск из окна командной строки.
     * <p>
     * На Windows нельзя передавать разобранную команду списком аргументов: JDK
     * оборачивает в кавычки только аргументы с пробелами и не экранирует кавычки
     * внутри аргумента. Из-за этого адрес базы дошёл бы до 1С без кавычек внутри,
     * а значение с пробелом распалось бы на два аргумента. Поэтому команда целиком
     * передаётся cmd.exe — дочерний процесс получает ту же командную строку,
     * которую видит пользователь в окне вывода.
     * <p>
     * Вне Windows командный интерпретатор не участвует, поэтому используются
     * разобранные аргументы (см. {@link CommandBuilder#parse(String)}).
     */
    public static List<String> toProcessCommand(String command) {
        if (command == null || command.trim().isEmpty())
            return Collections.emptyList();
        if (IS_WINDOWS)
            return Arrays.asList("cmd.exe", "/c", QUOTE + command + QUOTE);
        return CommandBuilder.parse(command);
    }

    /**
     * Запускает команду и ждёт её завершения не более {@link #WAIT_TIMEOUT_SECONDS} секунд.
     * <p>
     * Вывод процесса (stdout + stderr объединены) читается до закрытия потока, после
     * чего ожидается завершение процесса. Вывод полезен: cmd.exe пишет в него текст
     * ошибки, например когда путь к платформе указан неверно.
     *
     * @param command полная строка команды (как в поле вывода)
     * @return результат запуска
     * @throws Exception если процесс не удалось запустить
     */
    public static RunResult run(String command) throws Exception {
        ProcessBuilder pb = new ProcessBuilder(toProcessCommand(command));
        pb.redirectErrorStream(true);
        Process process = pb.start();

        BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
        StringBuilder output = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null)
            output.append(line).append("\n");

        boolean finished = process.waitFor(WAIT_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        if (finished) {
            return new RunResult(true, process.exitValue(), output.toString().trim());
        }
        return new RunResult(false, 0, "");
    }
}
