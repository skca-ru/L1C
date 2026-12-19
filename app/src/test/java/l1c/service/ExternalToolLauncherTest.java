package l1c.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Тесты поиска внешних утилит (SSMS).
 */
class ExternalToolLauncherTest {

    @Test
    @DisplayName("versionNumberFromName: первое число в имени")
    void versionNumberFromName() {
        assertEquals(22, ExternalToolLauncher.versionNumberFromName("Microsoft SQL Server Management Studio 22"));
        assertEquals(150, ExternalToolLauncher.versionNumberFromName("150"));
        assertEquals(17, ExternalToolLauncher.versionNumberFromName("SQLServerManager17.msc"));
        assertEquals(0, ExternalToolLauncher.versionNumberFromName("no digits here"));
        assertEquals(0, ExternalToolLauncher.versionNumberFromName(""));
    }

    @Test
    @DisplayName("versionNumberFromName: слишком длинное число обрезается до 9 цифр")
    void versionNumberOverflow() {
        // Число длиннее 9 цифр не бросает NumberFormatException, а берётся по первым 9 цифрам
        assertEquals(123456789, ExternalToolLauncher.versionNumberFromName("12345678901234567890"));
    }

    @Test
    @DisplayName("ssmsInDirectory: современная раскладка Common7\\IDE\\Ssms.exe")
    void modernLayout(@TempDir Path tempDir) throws IOException {
        Path exe = tempDir.resolve("Common7").resolve("IDE").resolve("Ssms.exe");
        Files.createDirectories(exe.getParent());
        Files.createFile(exe);

        String found = ExternalToolLauncher.ssmsInDirectory(tempDir.toFile());
        assertNotNull(found);
        assertTrue(found.endsWith("Ssms.exe"));
        assertTrue(new File(found).isFile());
    }

    @Test
    @DisplayName("ssmsInDirectory: классическая раскладка <версия>\\Tools\\Binn\\Ssms.exe")
    void classicLayout(@TempDir Path tempDir) throws IOException {
        Path exe = tempDir.resolve("150").resolve("Tools").resolve("Binn").resolve("Ssms.exe");
        Files.createDirectories(exe.getParent());
        Files.createFile(exe);

        String found = ExternalToolLauncher.ssmsInDirectory(tempDir.toFile());
        assertNotNull(found);
        assertEquals(exe.toFile().getAbsolutePath(), found);
    }

    @Test
    @DisplayName("ssmsInDirectory: ManagementStudio\\Ssms.exe")
    void managementStudioLayout(@TempDir Path tempDir) throws IOException {
        Path exe = tempDir.resolve("150").resolve("Tools").resolve("Binn")
                .resolve("ManagementStudio").resolve("Ssms.exe");
        Files.createDirectories(exe.getParent());
        Files.createFile(exe);

        String found = ExternalToolLauncher.ssmsInDirectory(tempDir.toFile());
        assertNotNull(found);
        assertEquals(exe.toFile().getAbsolutePath(), found);
    }

    @Test
    @DisplayName("ssmsInDirectory: из нескольких версий выбирается самая новая")
    void choosesNewestVersion(@TempDir Path tempDir) throws IOException {
        Path oldExe = tempDir.resolve("150").resolve("Tools").resolve("Binn").resolve("Ssms.exe");
        Path newExe = tempDir.resolve("170").resolve("Tools").resolve("Binn").resolve("Ssms.exe");
        Files.createDirectories(oldExe.getParent());
        Files.createDirectories(newExe.getParent());
        Files.createFile(oldExe);
        Files.createFile(newExe);

        String found = ExternalToolLauncher.ssmsInDirectory(tempDir.toFile());
        assertEquals(newExe.toFile().getAbsolutePath(), found);
    }

    @Test
    @DisplayName("ssmsInDirectory: пустой каталог — null")
    void emptyDirectory(@TempDir Path tempDir) {
        assertNull(ExternalToolLauncher.ssmsInDirectory(tempDir.toFile()));
    }
}
