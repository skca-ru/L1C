package l1c.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.Arrays;
import java.util.Collections;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;

import l1c.CommandBuilder;

/**
 * Проверка запуска команд через {@link ProcessRunner}: разбор аргументов
 * {@link ProcessRunner#toProcessCommand(String)} и поведение {@link ProcessRunner#run(String)}
 * — успешный запуск с выводом, ненулевой код возврата и «фоновый» режим
 * (процесс не завершился за таймаут — результат finished=false, вызывающий поток не блокируется).
 */
class ProcessRunnerTest {

    private static final String JAVA_EXE =
            System.getProperty("java.home") + File.separator + "bin" + File.separator
                    + (ProcessRunner.IS_WINDOWS ? "java.exe" : "java");

    // --- toProcessCommand ---

    @Test
    @DisplayName("Пустая команда даёт пустой список аргументов")
    void emptyCommandGivesEmptyArguments() {
        assertEquals(Collections.emptyList(), ProcessRunner.toProcessCommand(null));
        assertEquals(Collections.emptyList(), ProcessRunner.toProcessCommand(""));
        assertEquals(Collections.emptyList(), ProcessRunner.toProcessCommand("   "));
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    @DisplayName("На Windows команда целиком отдаётся cmd.exe в кавычках")
    void windowsCommandPassedToCmdVerbatim() {
        String command = "\"C:\\Program Files\\1cv8\\common\\1cestart.exe\" ENTERPRISE /N Admin";

        assertEquals(Arrays.asList("cmd.exe", "/c", "\"" + command + "\""),
                ProcessRunner.toProcessCommand(command));
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    @DisplayName("Вне Windows команда разбирается на аргументы без cmd.exe")
    void nonWindowsCommandIsParsed() {
        String command = "/bin/echo hello world";

        assertEquals(CommandBuilder.parse(command), ProcessRunner.toProcessCommand(command));
    }

    // --- run ---

    @Test
    @DisplayName("Команда с ненулевым кодом возврата: finished=true, exitCode != 0, вывод накоплен")
    void failingCommandReturnsExitCode() throws Exception {
        // несуществующий класс — java завершается с кодом 1 и сообщением об ошибке в stderr
        ProcessRunner.RunResult result = ProcessRunner.run("\"" + JAVA_EXE + "\" -cp . NoSuchClassMain");

        assertTrue(result.isFinished(), "процесс должен успеть завершиться");
        assertEquals(1, result.getExitCode());
        assertTrue(result.getOutput().contains("NoSuchClassMain"),
                "в выводе должно быть имя класса: " + result.getOutput());
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    @DisplayName("Долгий процесс не блокирует вызывающий поток: finished=false, вывод пуст")
    void longRunningProcessIsReportedAsBackground() throws Exception {
        // ping -t — бесконечный пинг: процесс жив, пока жив тест.
        // До исправления readLine() до EOF блокировал поток до закрытия stdout,
        // и ветка «фоновый процесс» была недостижима.
        long start = System.nanoTime();
        ProcessRunner.RunResult result = ProcessRunner.run("ping -t 127.0.0.1");
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;

        assertFalse(result.isFinished(), "ping -t не должен успеть завершиться за таймаут");
        assertEquals(0, result.getExitCode(), "для фонового процесса код возврата не определён");
        assertEquals("", result.getOutput(), "вывод фонового процесса не ожидается");
        // run() должен вернуть управление примерно за таймаут, а не ждать завершения процесса
        assertTrue(elapsedMs < ProcessRunner.WAIT_TIMEOUT_SECONDS * 1000L + 2000,
                "run() завис на " + elapsedMs + " мс");
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    @DisplayName("Вне Windows фоновый режим проверяется через sleep")
    void longRunningProcessIsReportedAsBackgroundUnix() throws Exception {
        long start = System.nanoTime();
        ProcessRunner.RunResult result = ProcessRunner.run("sleep 30");
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;

        assertFalse(result.isFinished(), "sleep 30 не должен успеть завершиться за таймаут");
        assertTrue(elapsedMs < ProcessRunner.WAIT_TIMEOUT_SECONDS * 1000L + 2000,
                "run() завис на " + elapsedMs + " мс");
    }
}