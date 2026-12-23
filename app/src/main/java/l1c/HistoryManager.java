package l1c;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;

/**
 * Управление историей адресов, заметок и команд 1С
 */
public class HistoryManager {
    private static final int MAX_HISTORY_SIZE = AppConstants.MAX_HISTORY_SIZE;
    
    private ObservableList<String> historyList;
    private ObservableList<String> processingHistoryList;
    private ObservableList<String> prefixHistoryList;
    private Map<String, ObservableList<CommandEntry>> commandHistoryLists;
    private Map<String, String> notesMap;  // адрес -> заметка
    
    /**
     * Запись истории команды с временем последнего использования и режимом запуска
     */
    public static class CommandEntry {
        public final String command;
        public final long lastUsed;
        public final String runMode;  // Режим запуска: "Конфигуратор", "Тонкий клиент", "Толстый клиент (Управляемое)" и т.д.

        /** Признак избранной команды: такие команды всегда первыми в списке и не удаляются автоматически */
        public boolean favorite;
        /** Комментарий пользователя к избранной команде (например, назначение команды запуска) */
        public String comment;

        public CommandEntry(String command, long lastUsed) {
            this(command, lastUsed, "");
        }
        
        public CommandEntry(String command, long lastUsed, String runMode) {
            this.command = command;
            this.lastUsed = lastUsed;
            this.runMode = runMode != null ? runMode : "";
        }

        public CommandEntry(String command, long lastUsed, String runMode, boolean favorite, String comment) {
            this(command, lastUsed, runMode);
            this.favorite = favorite;
            this.comment = comment != null ? comment : "";
        }
        
        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (o == null || getClass() != o.getClass()) return false;
            CommandEntry that = (CommandEntry) o;
            return command.equals(that.command);
        }
        
        @Override
        public int hashCode() {
            return command.hashCode();
        }
    }
    
    public HistoryManager() {
        historyList = FXCollections.observableArrayList(loadHistoryList());
        processingHistoryList = FXCollections.observableArrayList(loadProcessingHistoryList());
        prefixHistoryList = FXCollections.observableArrayList(loadPrefixHistoryList());
        commandHistoryLists = new HashMap<>();
        commandHistoryLists.put("x86", FXCollections.observableArrayList(loadCommandHistoryList("x86")));
        commandHistoryLists.put("x64", FXCollections.observableArrayList(loadCommandHistoryList("x64")));
        commandHistoryLists.put("x86_64", commandHistoryLists.get("x64"));
        notesMap = loadNotes();
    }
    
    /**
     * Получить список истории как ObservableList (для использования в ComboBox)
     */
    public ObservableList<String> getHistoryList() {
        return historyList;
    }

    /**
     * Получить список истории внешних обработок/отчетов для ComboBox.
     */
    public ObservableList<String> getProcessingHistoryList() {
        return processingHistoryList;
    }

    /**
     * Получить список истории префиксов идентификаторов для ComboBox.
     */
    public ObservableList<String> getPrefixHistoryList() {
        return prefixHistoryList;
    }

    /**
     * Добавить префикс в историю. Пустые значения игнорируются.
     * Дубликаты перемещаются в начало списка.
     */
    public void addPrefixToHistory(String prefix) {
        if (prefix == null || prefix.trim().isEmpty()) return;
        String value = prefix.trim();
        prefixHistoryList.remove(value);
        prefixHistoryList.add(0, value);
        while (prefixHistoryList.size() > MAX_HISTORY_SIZE) {
            prefixHistoryList.remove(prefixHistoryList.size() - 1);
        }
        saveHistoryToXml();
    }

    /**
     * Получить историю команд для платформы.
     */
    public ObservableList<CommandEntry> getCommandHistoryList(String platform) {
        return commandHistoryLists.get(normalizePlatform(platform));
    }

    /**
     * Добавить команду в историю запусков для платформы.
     * Если команда уже есть — обновляется время использования и режим запуска,
     * при этом избранное состояние и комментарий сохраняются.
     */
    public void addCommandToHistory(String platform, String command, String runMode) {
        if (command == null || command.trim().isEmpty()) return;
        ObservableList<CommandEntry> commands = getCommandHistoryList(platform);
        String value = command.trim();
        long now = System.currentTimeMillis();
        
        // Проверяем, есть ли уже такая команда
        for (int i = 0; i < commands.size(); i++) {
            if (commands.get(i).command.equals(value)) {
                // Обновляем timestamp, сохраняем избранное и комментарий
                commands.remove(i);
                commands.add(new CommandEntry(value, now, runMode,
                        isFavoriteCommand(commands, value), getFavoriteComment(commands, value)));
                trimHistory(commands);
                sortCommands(commands);
                saveHistoryToXml();
                return;
            }
        }
        
        // Если команды не было — добавляем новую
        commands.add(new CommandEntry(value, now, runMode));
        trimHistory(commands);
        sortCommands(commands);
        saveHistoryToXml();
    }

    /**
     * Отметить команду как избранную или снять отметку.
     * Избранная команда перемещается в начало списка.
     */
    public void setFavorite(String platform, String command, boolean favorite) {
        if (command == null || command.trim().isEmpty()) return;
        ObservableList<CommandEntry> commands = getCommandHistoryList(platform);
        for (int i = 0; i < commands.size(); i++) {
            CommandEntry entry = commands.get(i);
            if (entry.command.equals(command.trim())) {
                entry.favorite = favorite;
                commands.remove(i);
                commands.add(entry);
                sortCommands(commands);
                saveHistoryToXml();
                return;
            }
        }
    }

    /**
     * Сохранить комментарий к избранной команде.
     */
    public void setFavoriteComment(String platform, String command, String comment) {
        if (command == null) return;
        ObservableList<CommandEntry> commands = getCommandHistoryList(platform);
        for (CommandEntry entry : commands) {
            if (entry.command.equals(command.trim())) {
                entry.comment = comment != null ? comment.trim() : "";
                saveHistoryToXml();
                return;
            }
        }
    }

    /**
     * Удалить команду из истории запусков платформы.
     *
     * <p>Вызывается из окна истории (контекстное меню «Удалить»).
     * Формат {@code history.xml} не меняется — команда просто исчезает из узла {@code commands}.
     *
     * @param platform платформа (x86/x64/x86_64)
     * @param command  полная строка команды запуска
     */
    public void removeCommand(String platform, String command) {
        if (command == null || command.trim().isEmpty()) return;
        ObservableList<CommandEntry> commands = getCommandHistoryList(platform);
        boolean removed = commands.removeIf(entry -> entry.command.equals(command.trim()));
        if (removed) {
            saveHistoryToXml();
        }
    }

    /**
     * Проверить, находится ли команда в избранном.
     */
    public boolean isFavorite(String platform, String command) {
        if (command == null) return false;
        for (CommandEntry entry : getCommandHistoryList(platform)) {
            if (entry.command.equals(command.trim())) {
                return entry.favorite;
            }
        }
        return false;
    }

    /**
     * Сортировка истории команд: избранное — в начале списка,
     * внутри групп — по убыванию времени последнего использования.
     */
    private static void sortCommands(List<CommandEntry> commands) {
        commands.sort(Comparator
                .comparing((CommandEntry e) -> !e.favorite)
                .thenComparing(Comparator.comparingLong((CommandEntry e) -> e.lastUsed).reversed()));
    }

    /**
     * Обрезка истории до MAX_HISTORY_SIZE.
     * Избранные команды автоматически не удаляются.
     */
    private static void trimHistory(ObservableList<CommandEntry> commands) {
        while (commands.size() > MAX_HISTORY_SIZE) {
            int removeIndex = -1;
            for (int i = commands.size() - 1; i >= 0; i--) {
                if (!commands.get(i).favorite) {
                    removeIndex = i;
                    break;
                }
            }
            if (removeIndex < 0) {
                // Все команды в избранном — историю не обрезаем
                return;
            }
            commands.remove(removeIndex);
        }
    }

    private static boolean isFavoriteCommand(List<CommandEntry> commands, String command) {
        for (CommandEntry entry : commands) {
            if (entry.command.equals(command)) {
                return entry.favorite;
            }
        }
        return false;
    }

    private static String getFavoriteComment(List<CommandEntry> commands, String command) {
        for (CommandEntry entry : commands) {
            if (entry.command.equals(command)) {
                return entry.comment;
            }
        }
        return "";
    }
    
    /**
     * Получить заметку для адреса
     */
    public String getNote(String address) {
        if (address == null || address.isEmpty()) return null;
        return notesMap.get(address);
    }
    
    /**
     * Сохранить заметку для адреса
     */
    public void saveNote(String address, String note) {
        if (address == null || address.isEmpty()) return;
        if (note == null || note.trim().isEmpty()) {
            notesMap.remove(address);
        } else {
            notesMap.put(address, note.trim());
        }
        saveHistoryToXml();
    }
    
    /**
     * Добавить адрес в историю
     */
    public void addToHistory(String address) {
        if (address == null || address.isEmpty()) return;
        historyList.remove(address);
        historyList.add(0, address);
        while (historyList.size() > MAX_HISTORY_SIZE) {
            historyList.remove(historyList.size() - 1);
        }
        saveHistoryToXml();
    }

    /**
     * Добавить путь внешней обработки/отчета в историю.
     */
    public void addProcessingToHistory(String processingPath) {
        if (processingPath == null || processingPath.trim().isEmpty()) return;
        String value = processingPath.trim();
        processingHistoryList.remove(value);
        processingHistoryList.add(0, value);
        while (processingHistoryList.size() > MAX_HISTORY_SIZE) {
            processingHistoryList.remove(processingHistoryList.size() - 1);
        }
        saveHistoryToXml();
    }
    
    /**
     * Удалить адрес из истории (и его заметку)
     */
    public void removeFromHistory(String address) {
        historyList.remove(address);
        notesMap.remove(address);
        saveHistoryToXml();
    }
    
    /**
     * Получить путь к файлу истории
     */
    private static Path getHistoryPath() {
        String userHome = System.getProperty("user.home");
        Path dir = Paths.get(userHome, AppConstants.APP_DATA_DIR);
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            System.err.println("Не удалось создать директорию для истории: " + dir);
        }
        return dir.resolve(AppConstants.HISTORY_FILE);
    }
    
    /**
     * Получить только текстовое содержимое самого узла (без дочерних элементов)
     */
    private static String getDirectTextContent(Element elem) {
        NodeList children = elem.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if (child.getNodeType() == Node.TEXT_NODE) {
                return child.getTextContent().trim();
            }
        }
        return null;
    }
    
    /**
     * Загрузить историю из XML файла
     */
    private static List<String> loadHistoryList() {
        List<String> list = new ArrayList<>();
        Path path = getHistoryPath();
        if (!Files.exists(path)) {
            createDefaultHistoryFile(path);
            return list;
        }
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            DocumentBuilder builder = factory.newDocumentBuilder();
            Document doc = builder.parse(path.toFile());
            NodeList addrNodes = doc.getElementsByTagName("address");
            for (int i = 0; i < addrNodes.getLength(); i++) {
                Element addrElem = (Element) addrNodes.item(i);
                String addr = getDirectTextContent(addrElem);
                if (addr != null && !addr.trim().isEmpty() && !list.contains(addr.trim())) {
                    list.add(addr.trim());
                }
            }
        } catch (ParserConfigurationException | SAXException | IOException e) {
            System.err.println("Ошибка загрузки истории из XML. Будет создан новый файл.");
            e.printStackTrace();
            createDefaultHistoryFile(path);
        }
        return list;
    }

    /**
     * Загрузить историю внешних обработок/отчетов из XML файла.
     */
    private static List<String> loadProcessingHistoryList() {
        List<String> list = new ArrayList<>();
        Path path = getHistoryPath();
        if (!Files.exists(path)) {
            createDefaultHistoryFile(path);
            return list;
        }
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            DocumentBuilder builder = factory.newDocumentBuilder();
            Document doc = builder.parse(path.toFile());
            NodeList fileNodes = doc.getElementsByTagName("processingFile");
            for (int i = 0; i < fileNodes.getLength(); i++) {
                Element fileElem = (Element) fileNodes.item(i);
                String filePath = getDirectTextContent(fileElem);
                if (filePath != null && !filePath.trim().isEmpty() && !list.contains(filePath.trim())) {
                    list.add(filePath.trim());
                }
            }
        } catch (ParserConfigurationException | SAXException | IOException e) {
            System.err.println("Ошибка загрузки истории внешних обработок из XML.");
            e.printStackTrace();
        }
        return list;
    }

    /**
     * Загрузить историю префиксов идентификаторов из XML файла.
     */
    private static List<String> loadPrefixHistoryList() {
        List<String> list = new ArrayList<>();
        Path path = getHistoryPath();
        if (!Files.exists(path)) {
            createDefaultHistoryFile(path);
            return list;
        }
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            DocumentBuilder builder = factory.newDocumentBuilder();
            Document doc = builder.parse(path.toFile());
            NodeList prefixNodes = doc.getElementsByTagName("prefix");
            for (int i = 0; i < prefixNodes.getLength(); i++) {
                Element prefixElem = (Element) prefixNodes.item(i);
                String prefix = getDirectTextContent(prefixElem);
                if (prefix != null && !prefix.trim().isEmpty() && !list.contains(prefix.trim())) {
                    list.add(prefix.trim());
                }
            }
        } catch (ParserConfigurationException | SAXException | IOException e) {
            System.err.println("Ошибка загрузки истории префиксов из XML.");
            e.printStackTrace();
        }
        return list;
    }

    private static List<CommandEntry> loadCommandHistoryList(String platform) {
        List<CommandEntry> list = new ArrayList<>();
        Path path = getHistoryPath();
        if (!Files.exists(path)) return list;
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            DocumentBuilder builder = factory.newDocumentBuilder();
            Document doc = builder.parse(path.toFile());
            NodeList commandNodes = doc.getElementsByTagName("command");
            for (int i = 0; i < commandNodes.getLength(); i++) {
                Element commandElem = (Element) commandNodes.item(i);
                if (!platform.equals(commandElem.getAttribute("platform"))) continue;
                String command = commandElem.getTextContent().trim();
                if (command.isEmpty()) continue;
                
                // Загружаем timestamp из атрибута lastUsed
                String lastUsedAttr = commandElem.getAttribute("lastUsed");
                long lastUsed = 0;
                if (!lastUsedAttr.isEmpty()) {
                    try {
                        lastUsed = Long.parseLong(lastUsedAttr);
                    } catch (NumberFormatException ignored) {
                    }
                }
                
                // Загружаем режим запуска из атрибута runMode
                String runMode = commandElem.getAttribute("runMode");

                // Загружаем признаки избранного и комментарий
                boolean favorite = "true".equalsIgnoreCase(commandElem.getAttribute("favorite"));
                String comment = commandElem.getAttribute("comment");

                // Проверяем дубликаты (по команде, берём первый с наибольшим timestamp)
                boolean alreadyAdded = false;
                for (CommandEntry entry : list) {
                    if (entry.command.equals(command)) {
                        if (lastUsed > entry.lastUsed) {
                            // Заменяем на более свежий, сохраняя избранное и комментарий
                            list.remove(entry);
                            list.add(new CommandEntry(command, lastUsed, runMode,
                                    favorite || entry.favorite,
                                    !comment.isEmpty() ? comment : entry.comment));
                        } else if (favorite || !comment.isEmpty()) {
                            entry.favorite = entry.favorite || favorite;
                            if (!comment.isEmpty()) entry.comment = comment;
                        }
                        alreadyAdded = true;
                        break;
                    }
                }
                if (!alreadyAdded) {
                    list.add(new CommandEntry(command, lastUsed, runMode, favorite, comment));
                }
            }
            sortCommands(list);
        } catch (ParserConfigurationException | SAXException | IOException e) {
            System.err.println("Ошибка загрузки истории команд.");
            e.printStackTrace();
        }
        return list;
    }

    private static String normalizePlatform(String platform) {
        return "x86_64".equals(platform) ? "x64" : platform;
    }
    
    /**
     * Загрузить заметки из XML файла
     */
    private Map<String, String> loadNotes() {
        Map<String, String> map = new LinkedHashMap<>();
        Path path = getHistoryPath();
        if (!Files.exists(path)) {
            return map;
        }
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            DocumentBuilder builder = factory.newDocumentBuilder();
            Document doc = builder.parse(path.toFile());
            NodeList addrNodes = doc.getElementsByTagName("address");
            for (int i = 0; i < addrNodes.getLength(); i++) {
                Element addrElem = (Element) addrNodes.item(i);
                String addr = getDirectTextContent(addrElem);
                if (addr == null || addr.trim().isEmpty()) continue;
                
                String note = getNoteFromElement(addrElem);
                if (note != null && !note.isEmpty()) {
                    map.put(addr.trim(), note);
                }
            }
        } catch (Exception e) {
            System.err.println("Ошибка загрузки заметок из XML.");
            e.printStackTrace();
        }
        return map;
    }
    
    /**
     * Извлечь текст заметки из элемента <address>
     */
    private static String getNoteFromElement(Element addrElem) {
        NodeList children = addrElem.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if ("note".equals(child.getNodeName())) {
                String text = child.getTextContent();
                return text != null ? text : "";
            }
        }
        return null;
    }
    
    /**
     * Сохранить историю в XML файл
     */
    private void saveHistoryToXml() {
        Path path = getHistoryPath();
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            DocumentBuilder builder = factory.newDocumentBuilder();
            Document doc = builder.newDocument();

            Element root = doc.createElement("history");
            doc.appendChild(root);

            root.appendChild(doc.createComment(RunYBaseHelpTexts.HISTORY_COMMENT));

            Element addresses = doc.createElement("addresses");
            root.appendChild(addresses);

            for (String addr : historyList) {
                Element addrElem = doc.createElement("address");
                addrElem.setTextContent(addr);
                
                // Добавляем заметку, если есть
                String note = notesMap.get(addr);
                if (note != null && !note.isEmpty()) {
                    Element noteElem = doc.createElement("note");
                    noteElem.setTextContent(note);
                    addrElem.appendChild(noteElem);
                }
                
                addresses.appendChild(addrElem);
            }

            Element processingFiles = doc.createElement("processingFiles");
            root.appendChild(processingFiles);

            for (String processingPath : processingHistoryList) {
                Element fileElem = doc.createElement("processingFile");
                fileElem.setTextContent(processingPath);
                processingFiles.appendChild(fileElem);
            }

            Element prefixes = doc.createElement("prefixes");
            root.appendChild(prefixes);

            for (String prefix : prefixHistoryList) {
                Element prefixElem = doc.createElement("prefix");
                prefixElem.setTextContent(prefix);
                prefixes.appendChild(prefixElem);
            }

            Element commands = doc.createElement("commands");
            root.appendChild(commands);
            for (String platform : List.of("x86", "x64")) {
                for (CommandEntry entry : commandHistoryLists.get(platform)) {
                    Element commandElem = doc.createElement("command");
                    commandElem.setAttribute("platform", platform);
                    commandElem.setAttribute("lastUsed", String.valueOf(entry.lastUsed));
                    if (entry.runMode != null && !entry.runMode.isEmpty()) {
                        commandElem.setAttribute("runMode", entry.runMode);
                    }
                    if (entry.favorite) {
                        commandElem.setAttribute("favorite", "true");
                    }
                    if (entry.comment != null && !entry.comment.isEmpty()) {
                        commandElem.setAttribute("comment", entry.comment);
                    }
                    commandElem.setTextContent(entry.command);
                    commands.appendChild(commandElem);
                }
            }

            TransformerFactory transformerFactory = TransformerFactory.newInstance();
            Transformer transformer = transformerFactory.newTransformer();
            transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
            transformer.setOutputProperty(OutputKeys.INDENT, "yes");
            transformer.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2");
            DOMSource source = new DOMSource(doc);
            StreamResult result = new StreamResult(path.toFile());
            transformer.transform(source, result);
        } catch (Exception e) {
            System.err.println("Ошибка сохранения истории в XML: " + e.getMessage());
            e.printStackTrace();
        }
    }
    
    /**
     * Создать файл истории по умолчанию (пустой)
     */
    private static void createDefaultHistoryFile(Path path) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            DocumentBuilder builder = factory.newDocumentBuilder();
            Document doc = builder.newDocument();

            Element root = doc.createElement("history");
            doc.appendChild(root);

            root.appendChild(doc.createComment(RunYBaseHelpTexts.HISTORY_COMMENT));

            Element addresses = doc.createElement("addresses");
            root.appendChild(addresses);

            Element processingFiles = doc.createElement("processingFiles");
            root.appendChild(processingFiles);

            Element prefixes = doc.createElement("prefixes");
            root.appendChild(prefixes);

            Element commands = doc.createElement("commands");
            root.appendChild(commands);

            TransformerFactory transformerFactory = TransformerFactory.newInstance();
            Transformer transformer = transformerFactory.newTransformer();
            transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
            transformer.setOutputProperty(OutputKeys.INDENT, "yes");
            transformer.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2");
            DOMSource source = new DOMSource(doc);
            StreamResult result = new StreamResult(path.toFile());
            transformer.transform(source, result);
        } catch (Exception e) {
            System.err.println("Не удалось создать файл истории по умолчанию: " + path);
            e.printStackTrace();
        }
    }
}
