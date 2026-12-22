package l1c.service;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import l1c.CommandBuilder;

/**
 * Поиск и запуск внешних утилит (1cestart.exe, SSMS) в типовых местах установки.
 * Не зависит от JavaFX и UI-состояния, поэтому пригодна для unit-тестов.
 */
public final class ExternalToolLauncher {

    /** Типовые пути стандартной программы запуска 1С (1cestart.exe). */
    private static final List<String> STARTER_PATHS = List.of(
            CommandBuilder.PATH_1CESTART_X64,
            CommandBuilder.PATH_1CESTART_X86);

    private ExternalToolLauncher() {
    }

    /**
     * Ищет стандартную программу запуска 1С (1cestart.exe) в типовых местах
     * установки и запускает её.
     *
     * @return путь к запущенной программе или null, если 1cestart.exe не найден
     * @throws IOException если процесс не удалось запустить
     */
    public static String launchStandard1CStart() throws IOException {
        String foundPath = null;
        for (String path : STARTER_PATHS) {
            if (Files.exists(Paths.get(path))) {
                foundPath = path;
                break;
            }
        }
        if (foundPath == null) {
            return null;
        }
        new ProcessBuilder(foundPath).start();
        return foundPath;
    }

    /**
     * Ищет SQL Server Management Studio (Ssms.exe) в типовых местах установки
     * и запускает её.
     *
     * @return путь к запущенной программе или null, если SSMS не найден
     * @throws IOException если процесс не удалось запустить
     */
    public static String launchMsSqlAdminTool() throws IOException {
        String ssmsPath = findSsmsPath();
        if (ssmsPath == null) {
            return null;
        }
        new ProcessBuilder(List.of(ssmsPath)).start();
        return ssmsPath;
    }

    /**
     * Ищет Ssms.exe в типовых местах установки SSMS. Обходятся оба каталога
     * Program Files; внутри каталога сначала берутся версии с большим номером.
     * Возвращает путь к первой найденной программе или null.
     */
    public static String findSsmsPath() {
        for (String root : new String[] { "C:\\Program Files", "C:\\Program Files (x86)" }) {
            List<File> sqlDirs = new ArrayList<>();
            File[] dirs = new File(root).listFiles(File::isDirectory);
            if (dirs != null) {
                for (File dir : dirs) {
                    if (dir.getName().toLowerCase(Locale.ROOT).startsWith("microsoft sql server")) {
                        sqlDirs.add(dir);
                    }
                }
            }
            sqlDirs.sort(Comparator.comparingInt((File f) -> versionNumberFromName(f.getName())).reversed());
            for (File dir : sqlDirs) {
                String path = ssmsInDirectory(dir);
                if (path != null) {
                    return path;
                }
            }
        }
        return null;
    }

    /**
     * Возвращает путь к Ssms.exe внутри каталога установки или null.
     * Поддержаны две раскладки: современная
     * &lt;каталог&gt;\Common7\IDE\Ssms.exe (SSMS 19 и новее) и старая
     * &lt;каталог&gt;\&lt;версия&gt;\Tools\Binn\[ManagementStudio]Ssms.exe.
     */
    public static String ssmsInDirectory(File installDir) {
        File modern = new File(installDir, "Common7\\IDE\\Ssms.exe");
        if (modern.isFile()) {
            return modern.getAbsolutePath();
        }

        File[] versionDirs = installDir.listFiles(File::isDirectory);
        if (versionDirs == null) {
            return null;
        }
        Arrays.sort(versionDirs, Comparator.comparingInt((File f) -> versionNumberFromName(f.getName())).reversed());
        for (File versionDir : versionDirs) {
            File managementStudio = new File(versionDir, "Tools\\Binn\\ManagementStudio\\Ssms.exe");
            if (managementStudio.isFile()) {
                return managementStudio.getAbsolutePath();
            }
            File classic = new File(versionDir, "Tools\\Binn\\Ssms.exe");
            if (classic.isFile()) {
                return classic.getAbsolutePath();
            }
        }
        return null;
    }

    /**
     * Первое число в имени каталога или файла (например,
     * «Microsoft SQL Server Management Studio 22» → 22, «150» → 150,
     * «SQLServerManager17.msc» → 17). Нужно, чтобы из нескольких установок
     * выбрать самую новую. Если цифр нет — 0.
     */
    public static int versionNumberFromName(String name) {
        int start = -1;
        for (int i = 0; i < name.length(); i++) {
            if (Character.isDigit(name.charAt(i))) {
                start = i;
                break;
            }
        }
        if (start < 0) {
            return 0;
        }
        int end = start;
        while (end < name.length() && Character.isDigit(name.charAt(end))) {
            end++;
        }
        try {
            return Integer.parseInt(name.substring(start, Math.min(end, start + 9)));
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
