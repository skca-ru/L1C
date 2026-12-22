package l1c.service;

import java.io.BufferedReader;
import java.io.IOException;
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

    /**
     * Максимум символов вывода процесса, сохраняемых в результате. Для фонового
     * процесса читалка продолжает читать поток (иначе переполнение pipe-буфера
     * заблокировало бы сам процесс), но сверх лимита вывод отбрасывается —
     * память ограничена, пока процесс жив.
     */
    private static final int MAX_OUTPUT_CHARS = 64 * 1024;

    /**
     * Сколько мс ждать завершения потока-читалки после завершения процесса.
     * После закрытия процесса readLine() возвращает null сразу, так что секунды
     * с запасом; по истечении результат используется как есть (StringBuffer
     * синхронизирован, видимость гарантирована).
     */
    private static final long READER_JOIN_TIMEOUT_MILLIS = 1000;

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
     * Вывод процесса читается в отдельном daemon-потоке: если читать его в вызывающем
     * потоке до {@code waitFor()}, поток блокируется до закрытия stdout (а это происходит
     * лишь при завершении процесса), и таймаут никогда не срабатывает — GUI-поток
     * «зависал» бы на всё время жизни долгоживущего процесса (например, клиента 1С).
     * Если процесс не завершился за отведённое время, результат возвращается как
     * {@code finished=false} без ожидания остатков вывода — такой процесс считается
     * запущенным в фоне.
     * <p>
     * Вывод процесса полезен: cmd.exe пишет в него текст ошибки, например когда путь
     * к платформе указан неверно.
     *
     * @param command полная строка команды (как в поле вывода)
     * @return результат запуска
     * @throws Exception если процесс не удалось запустить
     */
    public static RunResult run(String command) throws Exception {
        ProcessBuilder pb = new ProcessBuilder(toProcessCommand(command));
        pb.redirectErrorStream(true);
        Process process = pb.start();

        // Вывод читает отдельный daemon-поток: вызывающий поток не блокируется до EOF.
        // StringBuffer вместо StringBuilder: читалка пишет из своего потока, а результат
        // читается из вызывающего — синхронизация гарантирует видимость даже если
        // join истёк по таймауту. Сверх MAX_OUTPUT_CHARS вывод отбрасывается, чтобы
        // фоновый процесс не накапливал память неограниченно.
        StringBuffer output = new StringBuffer();
        Thread reader = new Thread(() -> {
            try (BufferedReader in = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = in.readLine()) != null) {
                    if (output.length() < MAX_OUTPUT_CHARS)
                        output.append(line).append("\n");
                }
            } catch (IOException e) {
                // Поток закрывается вместе с процессом — частичный вывод уже накоплен
            }
        }, "process-runner-output");
        reader.setDaemon(true);
        reader.start();

        boolean finished = process.waitFor(WAIT_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        if (!finished) {
            return new RunResult(false, 0, "");
        }
        // Процесс завершился: поток-читалка почти наверняка уже дочитала вывод
        reader.join(READER_JOIN_TIMEOUT_MILLIS);
        return new RunResult(true, process.exitValue(), output.toString().trim());
    }
}