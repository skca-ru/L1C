package l1c.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
 * — успешный запуск с выводом и ненулевой код возврата.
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
}
