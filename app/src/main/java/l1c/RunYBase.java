package l1c;

import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import javafx.scene.control.*;
import javafx.scene.control.Alert.AlertType;
import javafx.stage.*;
import javafx.util.Duration;
import javafx.scene.input.*;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javax.xml.parsers.*;
import org.w3c.dom.*;
import org.xml.sax.SAXException;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;

import l1c.dialogs.CommandHistoryDialog;
import l1c.dialogs.DatabaseSelectionDialog;
import l1c.dialogs.IdentifierDialog;
import l1c.dialogs.NoteDialog;
import l1c.dialogs.SavedUsersDialog;
import l1c.dialogs.UserCredentialsDialog;

public class RunYBase extends Application {

    // @formatter:off
    // #region ========== НАСТРОЙКИ ==========
    private static final boolean SHOW_DEBUG_PANEL    = false;
    private static final boolean SHOW_RUN_MESSAGE    = true;

    // #endregion ==================================
    // @formatter:on

    private HistoryManager historyManager;
    private ComboBox<String> addressComboBox;
    private ComboBoxWithMenuButton<String> addressControl;
    private TextArea outputArea86;
    private TextArea outputArea;
    private RadioButton designerRadio;
    private RadioButton thinRadio;
    private RadioButton thickOrdinaryRadio;
    private RadioButton thickManagedRadio;
    private RadioButton updateConfigRadio;
    private ToggleGroup modeGroup;
    private CheckBox priorityPlatformCheckbox;
    private CheckBox debugModeCheckbox;
    private CheckBox clearCacheCheckbox;
    private CheckBox executeProcessingCheckbox;
    private ComboBoxWithMenuButton<String> executeProcessingField;
    private ComboBox<String> debugProtocolCombo;
    private TextArea debugArea;
    private ObservableList<String> historyList;
    private CredentialsManager credentialsManager;

    private Button userCredentialsButton;
    private static final String CREDENTIALS_CLIPBOARD_PREFIX = "L1C_CREDENTIALS_V1:";

    // Кнопка «Сформировать»: её попап содержит динамические пункты с пользователями адреса
    private SplitMenuButton generateMenuButton;
    // Динамически добавляемые пункты попапа (заголовок + пользователи)
    private final List<MenuItem> generateUserMenuItems = new ArrayList<>();
    // Позиция вставки динамических пунктов — после «Без данных пользователя»
    private static final int GENERATE_USER_ITEMS_INDEX = 2;


    // Label для отображения имени БД и заметки под полем адреса
    private Label baseNameLabel;
    private TextArea baseNoteLabel;

    // Метки заголовков блоков команд (x86 и x64)
    private Label platformLabel86;
    private Label platformLabel64;
    // Цветные бейджи базы и режима в заголовках блоков команд (x86 и x64)
    private Label baseBadge86;
    private Label baseBadge64;
    private Label modeBadge86;
    private Label modeBadge64;


    // Для проверки есть адрес в списке зарегистрированных баз
    private Map<String, String> registeredAddressMap = new HashMap<>();

    // Контейнер для всех элементов интерфейса
    private VBox contentBox;

    // Главное окно — владелец всплывающих уведомлений (Popup)
    private Stage mainStage;

    // Последнее показанное уведомление, чтобы закрывать его перед новым
    private Popup activePopup;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage primaryStage) {

        credentialsManager = new CredentialsManager();

        // Создаём меню
        MenuBar menuBar = createMenuBar();

        // Корневой BorderPane без отступов
        BorderPane borderRoot = new BorderPane();
        borderRoot.setStyle("-fx-background-color: " + AppConstants.COLOR_BG + ";");
        borderRoot.setTop(menuBar);

        // Все остальные элементы помещаем в VBox с отступами
        contentBox = new VBox(8);
        contentBox.setPadding(new Insets(10));
        contentBox.setStyle("-fx-background-color: " + AppConstants.COLOR_BG + ";");

        // --- Область Адреса БД ---
        contentBox.getChildren().add(createAddressPanel());

        // --- Режим запуска ---
        contentBox.getChildren().add(createModePanel());

        // Разделитель между секциями (дополнительный отступ)
        contentBox.getChildren().add(new Region());

        // #region Блоки вывода команд для платформ
        createPlatformPanel("x86", 32);
        createPlatformPanel("x64", 64);
        // #endregion

        if (SHOW_DEBUG_PANEL) {
            contentBox.getChildren().add(new Label("Отладка (вывод команды и ошибок):"));
            debugArea = new TextArea();
            debugArea.setPrefRowCount(8);
            debugArea.setStyle(
                    "-fx-font-family: 'Consolas'; -fx-font-size: 11px; -fx-background-color: " + AppConstants.COLOR_OUTPUT_BG + ";");
            debugArea.setStyle(debugArea.getStyle() + "-fx-border-color: " + AppConstants.COLOR_ACCENT + ";");
            contentBox.getChildren().add(debugArea);
        } else {
            debugArea = new TextArea();
        }

        borderRoot.setCenter(contentBox);

        Scene scene = new Scene(borderRoot, 1050, SHOW_DEBUG_PANEL ? 700 : 500);

        // Стили приложения: подавляют фоны modena.css у внутренних частей кнопок (l1c/app.css)
        URL appCss = RunYBase.class.getResource("/l1c/app.css");
        if (appCss != null) {
            scene.getStylesheets().add(appCss.toExternalForm());
        }

        primaryStage.setTitle(String.format(AppConstants.WINDOW_TITLE, AppConstants.VERSION));
        primaryStage.setScene(scene);
        primaryStage.show();
        mainStage = primaryStage;

        installStandardEditContextMenu(addressComboBox.getEditor());
        installStandardEditContextMenu(outputArea);
        installStandardEditContextMenu(outputArea86);
        if (debugArea != null)
            installStandardEditContextMenu(debugArea);

        autoPasteFromClipboard();

        addressComboBox.requestFocus();

        // Загружаем список зарегистрированных баз для отображения имён
        try {
            List<BaseEntry> baseEntries = DatabaseListService.loadAndSortDatabases();
            if (!baseEntries.isEmpty()) {
                registeredAddressMap.clear();
                for (BaseEntry entry : baseEntries) {
                    registeredAddressMap.put(entry.connect, entry.name);
                }
            }
        } catch (Exception e) {
            // Игнорируем ошибку — просто не будем показывать имена баз
        }
    }

    /**
     * Добавляет текущий адрес из поля ввода в список зарегистрированных баз
     * (ibases.v8i)
     */
    private void addCurrentAddressToDatabaseList() {
        String address = getCurrentAddress();
        if (address.isEmpty()) {
            showAlert(Alert.AlertType.WARNING, "Предупреждение", "Нет адреса для добавления!");
            return;
        }

        try {
            // Проверяем, есть ли уже такой адрес
            List<BaseEntry> existing = DatabaseListService.loadAndSortDatabases();
            for (BaseEntry entry : existing) {
                if (entry.connect != null && entry.connect.equals(address)) {
                    showAlert(Alert.AlertType.INFORMATION, "Информация",
                            "Этот адрес уже есть в списке баз под именем:\n" + entry.name);
                    return;
                }
            }

            // Запрашиваем имя для новой базы
            TextInputDialog nameDialog = new TextInputDialog();
            nameDialog.setTitle("Добавление базы");
            nameDialog.setHeaderText("Введите имя для новой базы");
            nameDialog.setContentText("Имя базы:");
            Optional<String> result = nameDialog.showAndWait();

            if (result.isPresent() && !result.get().trim().isEmpty()) {
                String name = result.get().trim();
                DatabaseListService.addDatabaseEntry(address, name);
                // Обновляем карту для подсказок
                registeredAddressMap.put(address, name);
                showAlert(Alert.AlertType.INFORMATION, "Успешно",
                        "База '" + name + "' добавлена в список!\n" +
                                "Адрес: " + address);
            } else {
                showAlert(Alert.AlertType.WARNING, "Предупреждение",
                        "Имя не введено, добавление отменено.");
            }
        } catch (Exception e) {
            showAlert(Alert.AlertType.ERROR, "Ошибка",
                    "Ошибка при добавлении в список баз:\n" + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * Перечитывает файл ibases.v8i и обновляет registeredAddressMap
     */
    private void refreshDatabaseList() {
        try {
            List<BaseEntry> baseEntries = DatabaseListService.loadAndSortDatabases();
            if (!baseEntries.isEmpty()) {
                registeredAddressMap.clear();
                for (BaseEntry entry : baseEntries) {
                    registeredAddressMap.put(entry.connect, entry.name);
                }
            }
            showAutoClosingAlert(
                    """
                            Список баз обновлён.
                            Загружено записей:""" + " " + baseEntries.size(),
                    "Обновление", 3);
        } catch (Exception e) {
            showAlert(Alert.AlertType.ERROR, "Ошибка",
                    "Ошибка при обновлении списка баз:\n" + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * Копирует учётные данные (имя пользователя и пароль) для текущего адреса
     * в системный буфер обмена.
     */
    private void copyCredentials() {
        String address = getCurrentAddress();
        if (address.isEmpty()) {
            showAlert(Alert.AlertType.WARNING, "Предупреждение", "Нет адреса для копирования учётных данных!");
            return;
        }
        UserCredentials cred = credentialsManager.getMain(address);
        if (cred == null || cred.getUsername().isEmpty()) {
            showAlert(Alert.AlertType.WARNING, "Предупреждение", "Нет сохранённых учётных данных для этого адреса!");
            return;
        }
        ClipboardContent clipboardContent = new ClipboardContent();
        clipboardContent.putString(serializeCredentials(cred));
        Clipboard.getSystemClipboard().setContent(clipboardContent);
        showAutoClosingAlert("Учётные данные скопированы в буфер обмена для адреса:\n" + address,
                "Копирование", 3);
    }

    /**
     * Вставляет учётные данные из системного буфера обмена для текущего адреса.
     */
    private void pasteCredentials() {
        String address = getCurrentAddress();
        if (address.isEmpty()) {
            showAlert(Alert.AlertType.WARNING, "Предупреждение", "Нет адреса для вставки учётных данных!");
            return;
        }
        UserCredentials copiedCredentials = deserializeCredentials(Clipboard.getSystemClipboard().getString());
        if (copiedCredentials == null) {
            showAlert(Alert.AlertType.WARNING, "Предупреждение",
                    "В буфере обмена нет учётных данных, скопированных из программы!");
            return;
        }
        // Проверяем, не совпадает ли адрес с исходным (можно и не проверять)
        UserCredentials existing = credentialsManager.getMain(address);
        if (existing != null && existing.getUsername().equals(copiedCredentials.getUsername())) {
            // Если уже такие же данные, можно предупредить
            // int answer = showConfirmation("Учётные данные уже совпадают. Всё равно
            // заменить?");
            // if (answer != JOptionPane.YES_OPTION) return;
        }
        credentialsManager.put(address,
                new UserCredentials(copiedCredentials.getUsername(), copiedCredentials.getPassword()));
        // Вставленные данные становятся основным пользователем адреса (как раньше)
        credentialsManager.setMainUser(address, copiedCredentials.getUsername());
        updateUserButtonState();
        showAutoClosingAlert("Учётные данные вставлены для адреса:\n" + address, "Вставка", 3);
    }

    private String serializeCredentials(UserCredentials credentials) {
        Base64.Encoder encoder = Base64.getEncoder();
        return CREDENTIALS_CLIPBOARD_PREFIX
                + encoder.encodeToString(credentials.getUsername().getBytes(StandardCharsets.UTF_8))
                + ":"
                + encoder.encodeToString(credentials.getPassword().getBytes(StandardCharsets.UTF_8));
    }

    private UserCredentials deserializeCredentials(String clipboardText) {
        if (clipboardText == null || !clipboardText.startsWith(CREDENTIALS_CLIPBOARD_PREFIX)) {
            return null;
        }

        String[] parts = clipboardText.substring(CREDENTIALS_CLIPBOARD_PREFIX.length()).split(":", -1);
        if (parts.length != 2) {
            return null;
        }

        try {
            Base64.Decoder decoder = Base64.getDecoder();
            String username = new String(decoder.decode(parts[0]), StandardCharsets.UTF_8);
            String password = new String(decoder.decode(parts[1]), StandardCharsets.UTF_8);
            return username.isEmpty() ? null : new UserCredentials(username, password);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private Button createFlatButton(String text) {
        return UiFactory.createFlat(text);
    }

     private HBox createHelpOption(ComboBoxWithMenuButton option, TextField field, Button helpButton) {
        HBox box = new HBox(5, option, field, helpButton);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    private HBox createHelpOption(CheckBox option, Button helpButton) {
        HBox box = new HBox(3, option, helpButton);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    private HBox createHelpOption(CheckBox option, ComboBox<String> combo, Button helpButton) {
        HBox box = new HBox(5, option, combo, helpButton);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    private HBox createHelpOption(CheckBox option, TextField field, Button helpButton) {
        HBox box = new HBox(5, option, field, helpButton);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    private HBox createHelpOption(CheckBox option, ComboBoxWithMenuButton field, Button helpButton) {
        HBox box = new HBox(5, option, field, helpButton);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    /**
     * Создаёт VBox с кнопками Copy и Run для TextArea с командой
     * 
     * @param textArea TextArea с командой
     * @param platform название платформы для отображения (x86, x64 и т.д.)
     * @return VBox с кнопками
     */
    private VBox createRunCopyButtons(TextArea textArea, String platform) {
        VBox buttonPanel = new VBox(5);
        buttonPanel.setAlignment(Pos.CENTER);

        Button copyButton = UiFactory.create("Copy");
        copyButton.setMinWidth(80);
        copyButton.setPrefWidth(80);
        copyButton.setMaxWidth(80);
        copyButton.setTooltip(createTooltip("Копировать команду в буфер обмена"));
        copyButton.setOnAction(e -> copyToClipboard(textArea.getText(),
                textArea.getScene() != null ? textArea.getScene().getWindow() : null));

        Button runButton = UiFactory.create("Run");
        runButton.setMinWidth(80);
        runButton.setPrefWidth(80);
        runButton.setMaxWidth(80);
        runButton.setOnAction(e -> {
            String command = textArea.getText();
            String runMode = getRunModeFromCommand(command);
            historyManager.addCommandToHistory(platform, command, runMode);
            runCommand(command, platform);
        });

        buttonPanel.getChildren().addAll(copyButton, runButton);
        return buttonPanel;
    }

    /**
     * Показывает popup со списком исторических команд
     */
    private void showCommandHistoryPopup(Button anchorButton, String platform, TextArea textArea) {
        Popup popup = new Popup();
        popup.setAutoHide(true);

        VBox popupContent = new VBox(3);
        popupContent.setStyle("-fx-padding: 5; -fx-background-color: white; -fx-border-color: gray; -fx-border-width: 1px;");
        popupContent.setMaxWidth(800);
        popupContent.setPrefHeight(300);

        ObservableList<HistoryManager.CommandEntry> history = historyManager.getCommandHistoryList(platform);

        if (history == null || history.isEmpty()) {
            Label emptyLabel = new Label("История пуста");
            emptyLabel.setStyle("-fx-font-size: 14px; -fx-text-fill: gray;");
            popupContent.getChildren().add(emptyLabel);
        } else {
            for (HistoryManager.CommandEntry entry : history) {
                String cmd = entry.command;
                boolean favorite = entry.favorite;
                String comment = entry.comment != null ? entry.comment.trim() : "";
                String truncated = cmd.length() > 120 ? cmd.substring(0, 117) + "..." : cmd;

                final String fullCommand = cmd;
                if (favorite) {
                    // У избранных первой идёт главная информация — комментарий,
                    // сама команда показывается ниже мелким шрифтом
                    Label commentLabel = new Label(comment.isEmpty()
                            ? "Добавьте комментарий (F2) — по нему проще найти команду"
                            : comment);
                    commentLabel.setWrapText(true);
                    commentLabel.setMaxWidth(760);

                    Label commandLabel = new Label("★ " + truncated);
                    commandLabel.setWrapText(true);
                    commandLabel.setMaxWidth(760);

                    VBox row = new VBox(2, commentLabel, commandLabel);
                    String normalStyle = "-fx-padding: 4 6 4 6; -fx-cursor: hand; -fx-background-color: "
                            + AppConstants.COLOR_HIGHLIGHT_BG + ";";
                    String hoverStyle = "-fx-padding: 4 6 4 6; -fx-cursor: hand; -fx-background-color: #E8E0D0;";
                    String commentStyle = comment.isEmpty()
                            ? "-fx-font-size: 12px; -fx-font-style: italic; -fx-text-fill: #A08A50;"
                            : "-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: #5A4300;";
                    String commandStyle = "-fx-font-family: 'Consolas'; -fx-font-size: 11px; -fx-text-fill: #8A8A8A;";

                    row.setStyle(normalStyle);
                    commentLabel.setStyle(commentStyle);
                    commandLabel.setStyle(commandStyle);
                    Tooltip.install(row, new Tooltip(cmd));

                    row.setOnMouseEntered(e -> row.setStyle(hoverStyle));
                    row.setOnMouseExited(e -> row.setStyle(normalStyle));
                    row.setOnMouseClicked(e -> {
                        textArea.setText(fullCommand);
                        popup.hide();
                    });

                    popupContent.getChildren().add(row);
                } else {
                    Label commandLabel = new Label(truncated);
                    String baseStyle = "-fx-font-family: 'Consolas'; -fx-font-size: 14px; -fx-cursor: hand; -fx-padding: 3 5 3 5;";
                    String normalBg = "-fx-background-color: transparent;";
                    commandLabel.setStyle(baseStyle + normalBg);
                    commandLabel.setTooltip(new Tooltip(cmd));

                    commandLabel.setOnMouseEntered(e -> commandLabel.setStyle(baseStyle + "-fx-background-color: #E8E0D0;"));
                    commandLabel.setOnMouseExited(e -> commandLabel.setStyle(baseStyle + normalBg));
                    commandLabel.setOnMouseClicked(e -> {
                        textArea.setText(fullCommand);
                        popup.hide();
                    });

                    popupContent.getChildren().add(commandLabel);
                }
            }
        }

        popup.getContent().add(popupContent);

        // Позиционирование popup — показываем рядом с кнопкой
        javafx.stage.Stage stage = (javafx.stage.Stage) anchorButton.getScene().getWindow();
        popup.show(stage);
        popup.setAutoFix(true);
    }


    private MenuBar createMenuBar() {
        MenuBar menuBar = new MenuBar();
        menuBar.setStyle("-fx-padding: 0; -fx-background-insets: 0; -fx-background-radius: 0;");

        // Меню Файл
        Menu fileMenu = new Menu("_Файл");
        fileMenu.setStyle("-fx-padding: 5 10 5 10;");

        MenuItem open1CStartItem = new MenuItem("О_ткрыть стандартный запуск 1С");
        open1CStartItem.setOnAction(e -> launchStandard1CStart());

        MenuItem msSqlAdminItem = new MenuItem("_Утилита администрирования MS SQL");
        msSqlAdminItem.setOnAction(e -> launchMsSqlAdminTool());

        MenuItem exitItem = new MenuItem("Вы_ход");
        exitItem.setAccelerator(KeyCombination.valueOf("Shortcut+Q"));
        exitItem.setOnAction(e -> Platform.exit());

        fileMenu.getItems().addAll(open1CStartItem, msSqlAdminItem,
                new javafx.scene.control.SeparatorMenuItem(), exitItem);
        menuBar.getMenus().add(fileMenu);

        // Меню Инструменты
        Menu toolsMenu = new Menu("_Инструменты");
        toolsMenu.setStyle("-fx-padding: 5 10 5 10;");

        MenuItem identifierItem = new MenuItem("Сформировать _идентификатор...");
        identifierItem.setOnAction(e -> IdentifierDialog.show(this));
        toolsMenu.getItems().add(identifierItem);

        menuBar.getMenus().add(toolsMenu);

        // Меню Помощь
        Menu helpMenu = new Menu("_Помощь");
        helpMenu.setStyle("-fx-padding: 5 10 5 10;");

        MenuItem aboutItem = new MenuItem("О _программе");
        // Горячая клавиша F1 открывает окно "О программе"
        aboutItem.setAccelerator(KeyCombination.keyCombination("F1"));
        aboutItem.setOnAction(e -> showAboutDialog());

        helpMenu.getItems().add(aboutItem);
        menuBar.getMenus().add(helpMenu);

        return menuBar;
    }

    /**
     * Уменьшает собственные отступы составных частей сплит-кнопки: текстовой метки
     * и области стрелки. Иначе к полям самой кнопки добавляются поля модификатора
     * темы JavaFX и суммарные отступы слева/справа получаются слишком большими.
     */
    private void compactSplitButtonPadding(SplitMenuButton button) {
        button.skinProperty().addListener((obs, oldSkin, newSkin) -> applyCompactSplitButtonPadding(button));
        applyCompactSplitButtonPadding(button);
    }

    /** Задаёт компактные отступы метки и стрелки сплит-кнопки. */
    private void applyCompactSplitButtonPadding(SplitMenuButton button) {
        if (button.lookup(".label") instanceof Region) {
            ((Region) button.lookup(".label")).setStyle("-fx-padding: 0 2 0 6;");
        }
        if (button.lookup(".arrow-button") instanceof Region) {
            ((Region) button.lookup(".arrow-button")).setStyle("-fx-padding: 0 4 0 4;");
        }
    }

    /**
     * Создаёт панель с режимами запуска и опциями
     * 
     * @return VBox с панелью режимов и опций
     */
    private VBox createModePanel() {
        VBox panel = new VBox(8);
        panel.setStyle("-fx-background-color: " + AppConstants.COLOR_PANEL_BG + ";");
        panel.setPadding(new Insets(5));

        // Основная панель с переключателями режимов
        HBox modeRow = new HBox(15);
        modeRow.setAlignment(Pos.CENTER_LEFT);

        Label modeLabel = new Label("Режим запуска:");
        modeLabel.setStyle("-fx-font-weight: bold; -fx-font-size: 12px;");

        modeGroup = new ToggleGroup();
        designerRadio = new RadioButton("Конфигуратор");
        designerRadio.setToggleGroup(modeGroup);
        designerRadio.setSelected(true);
        thinRadio = new RadioButton("Предприятие");
        thinRadio.setToggleGroup(modeGroup);
        thickManagedRadio = new RadioButton("Толстый клиент (Управляемое приложение)");
        thickManagedRadio.setToggleGroup(modeGroup);
        thickOrdinaryRadio = new RadioButton("Толстый клиент (Обычное приложение)");
        thickOrdinaryRadio.setToggleGroup(modeGroup);

        updateConfigRadio = new RadioButton("Обновление конфигурации (версия 2, сервер)");
        updateConfigRadio.setToggleGroup(modeGroup);

        Button modeHelpButton = UiFactory.createHelp();
        modeHelpButton.setTooltip(createTooltip(RunYBaseHelpTexts.APP_MODE_INFO));
        modeHelpButton.setOnAction(e -> showAlert(Alert.AlertType.INFORMATION, "Справка: режимы запуска",
                RunYBaseHelpTexts.APP_MODE_INFO));

        modeRow.getChildren().addAll(modeLabel, designerRadio, thinRadio, thickManagedRadio, thickOrdinaryRadio, updateConfigRadio, modeHelpButton);

        // Панель с опциями (отладка, приоритет платформы)
        debugModeCheckbox = new CheckBox("Режим отладки");
        debugModeCheckbox.setSelected(true);
        debugModeCheckbox.setTooltip(createTooltip(RunYBaseHelpTexts.DEBUG_MODE_TOOLTIP));

        debugProtocolCombo = new ComboBox<>(FXCollections.observableArrayList("по умолчанию", "-tcp", "-http"));
        debugProtocolCombo.setValue("по умолчанию");
        debugProtocolCombo.setTooltip(createTooltip(RunYBaseHelpTexts.DEBUG_PROTOCOL_INFO));

        Button debugHelpButton = UiFactory.createHelp();
        debugHelpButton.setTooltip(createTooltip(RunYBaseHelpTexts.DEBUG_INFO));
        debugHelpButton.setOnAction(
                e -> showAlert(Alert.AlertType.INFORMATION, "Справка: параметр /Debug", RunYBaseHelpTexts.DEBUG_INFO));

        priorityPlatformCheckbox = new CheckBox("Приоритет платформы");
        priorityPlatformCheckbox.setTooltip(createTooltip(RunYBaseHelpTexts.APP_ARCH_TOOLTIP));

        Button helpButton = UiFactory.createHelp();
        helpButton.setTooltip(createTooltip(RunYBaseHelpTexts.APP_ARCH_INFO));
        helpButton.setOnAction(e -> showAlert(Alert.AlertType.INFORMATION, "Справка: параметр /AppArch",
                RunYBaseHelpTexts.APP_ARCH_INFO));

        clearCacheCheckbox = new CheckBox("Очистка кэша (/ClearCache)");
        clearCacheCheckbox.setTooltip(createTooltip(RunYBaseHelpTexts.CLEAR_CACHE_TOOLTIP));

        Button clearCacheHelpButton = UiFactory.createHelp();
        clearCacheHelpButton.setTooltip(createTooltip(RunYBaseHelpTexts.CLEAR_CACHE_INFO));
        clearCacheHelpButton.setOnAction(e -> showAlert(Alert.AlertType.INFORMATION, "Справка: параметр /ClearCache",
                RunYBaseHelpTexts.CLEAR_CACHE_INFO));

        executeProcessingCheckbox = new CheckBox("Внешняя обработка (/Execute)");
        executeProcessingCheckbox.setTooltip(createTooltip(RunYBaseHelpTexts.EXECUTE_PROCESSING_TOOLTIP));

        executeProcessingField = new ComboBoxWithMenuButton<String>("Введите имя файла внешней обработки", historyManager.getProcessingHistoryList(), "Путь к файлу внешнего отчета или обработки"); 
        executeProcessingField.setPrefWidth(250);
        //executeProcessingField.setStyle("-fx-background-color: " + AppConstants.COLOR_INPUT_BG + "; -fx-border-color: gray; -fx-border-width: 1px; -fx-border-radius: 3px;");
        executeProcessingField.setVisible(false);
        // Обработчик нажатия на кнопку выбора 
        executeProcessingField.getChoiceButton().setOnAction(e -> {
            FileChooser fileChooser = new FileChooser();
            fileChooser.setTitle("Выберите файл обработки");
            fileChooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Внешние обработки 1С (.epf)", "*.epf"),
                new FileChooser.ExtensionFilter("Внешние отчеты 1С (.erf)", "*.erf"),
                new FileChooser.ExtensionFilter("Все файлы", "*.*")
            );
            
            File selectedPath = fileChooser.showOpenDialog(null);
            if (selectedPath != null) {
                String processingPath = selectedPath.getAbsolutePath();
                executeProcessingField.getComboBox().getEditor().setText(processingPath);
                addProcessingToHistory(processingPath);
            }
        }); 
        executeProcessingCheckbox.selectedProperty().addListener((obs, oldVal, newVal) -> {
            executeProcessingField.setVisible(newVal);
        });

        Button executeHelpButton = UiFactory.createHelp();
        executeHelpButton.setTooltip(createTooltip(RunYBaseHelpTexts.EXECUTE_PROCESSING_INFO));
        executeHelpButton.setOnAction(e -> showAlert(Alert.AlertType.INFORMATION, "Справка: параметр /Execute",
                RunYBaseHelpTexts.EXECUTE_PROCESSING_INFO));

        HBox debugOption = createHelpOption(debugModeCheckbox, debugProtocolCombo, debugHelpButton);
        HBox platformOption = createHelpOption(priorityPlatformCheckbox, helpButton);
        HBox clearCacheOption = createHelpOption(clearCacheCheckbox, clearCacheHelpButton);
        HBox executeOption = createHelpOption(executeProcessingCheckbox, executeProcessingField, executeHelpButton);
        //HBox executeOption = new HBox(3, executeProcessingCheckbox );
        //box.setAlignment(Pos.CENTER_LEFT);
             
        HBox optionsRow = new HBox(15, debugOption, platformOption, clearCacheOption, executeOption);
        optionsRow.setAlignment(Pos.CENTER_LEFT);

        panel.getChildren().addAll(modeRow, optionsRow);
        return panel;
    }

    /**
     * Создаёт блок вывода команды для указанной платформы
     * 
     * @param platformName название платформы (x86 или x64)
     * @param bits         разрядность (32 или 64)
     */
    private void createPlatformPanel(String platformName, int bits) {
        // Метка с названием платформы — база и режим выводятся рядом отдельными бейджами
        String label = String.format("Команда для %d-битной платформы (%s):", bits, platformName);
        Label platformLabel = new Label(label);
        platformLabel.setStyle("-fx-font-weight: bold; -fx-font-size: 12px;");

        // Бейджи базы и режима — выделены цветом и рамкой, чтобы
        // не сливаться с остальным текстом заголовка
        Label baseBadge = UiFactory.createBadge("",
                AppConstants.COLOR_USER_HAS_CRED, AppConstants.COLOR_BADGE_BORDER_GREEN);
        Label modeBadge = UiFactory.createBadge(AppConstants.MODE_NOT_SPECIFIED,
                AppConstants.COLOR_HIGHLIGHT_BG, AppConstants.COLOR_BUTTON_BORDER);

        HBox headerRow = new HBox(8, platformLabel, baseBadge, modeBadge);
        headerRow.setAlignment(Pos.CENTER_LEFT);
        contentBox.getChildren().add(headerRow);

        // Сохраняем ссылки для обновления
        if (bits == 32) {
            platformLabel86 = platformLabel;
            baseBadge86 = baseBadge;
            modeBadge86 = modeBadge;
        } else {
            platformLabel64 = platformLabel;
            baseBadge64 = baseBadge;
            modeBadge64 = modeBadge;
        }


        // HBox с полем команды (TextArea + кнопка истории) и кнопками Run/Copy
        HBox platformRow = new HBox(5);
        platformRow.setAlignment(Pos.CENTER_LEFT);

        // Поле вывода команды и кнопка истории образуют единый контрол:
        // общая рамка контейнера, кнопка «…» пристыкована к правому краю
        BorderPane commandField = new BorderPane();
        HBox.setHgrow(commandField, Priority.ALWAYS);
        commandField.setStyle(String.format("""
                -fx-background-color: %s;
                -fx-border-color: %s;
                -fx-border-width: 1px;
                -fx-border-radius: 3px;
                -fx-background-radius: 3px;
                -fx-padding: 0;""",
                AppConstants.COLOR_INPUT_BG, AppConstants.NORMAL_BORDER_COLOR));

        // Создаём TextArea
        TextArea textArea = new TextArea();
        textArea.setWrapText(true);
        textArea.setPrefRowCount(4);
        textArea.setStyle("-fx-font-family: 'Consolas'; -fx-font-size: 11px; -fx-background-color: transparent;");
        textArea.setPadding(new Insets(3, 4, 3, 5));
        commandField.setCenter(textArea);

        // В JavaFX рамка TextArea рисуется на внутреннем ScrollPane,
        // а не на самом TextArea — поэтому применяем стиль через lookup.
        // applyCss + layout гарантируют, что Skin уже создан до lookup.
        textArea.applyCss();
        textArea.layout();
        javafx.scene.control.ScrollPane scrollPane = (javafx.scene.control.ScrollPane) textArea.lookup(".scroll-pane");
        if (scrollPane != null) {
            scrollPane.setStyle("-fx-background-color: transparent; -fx-background-insets: 0; -fx-background-radius: 0; -fx-padding: 0;");
        }
        javafx.scene.Node content = textArea.lookup(".content");
        if (content != null) {
            content.setStyle("-fx-background-color: transparent; -fx-background-insets: 0; -fx-background-radius: 0;");
        }

        // Кнопка истории команд — пристыкована к правому краю, тянется по высоте поля
        Button historyButton = UiFactory.createEllipsis(true);
        historyButton.setTooltip(createTooltip("История команд для этой платформы (открыть окно)"));
        historyButton.setOnAction(e -> CommandHistoryDialog.show(this, platformName, textArea));
        commandField.setRight(historyButton);

        // Сохраняем ссылку на TextArea в зависимости от разрядности
        if (bits == 32) {
            outputArea86 = textArea;
        } else {
            outputArea = textArea;
        }

        // Слушатель изменения текста команды — обновляет базу и режим в заголовке
        textArea.textProperty().addListener((obs, oldText, newText) -> {
            updatePlatformCommandLabel(platformName, newText);
        });

        // Создаём панель с кнопками

        VBox buttonPanel = createRunCopyButtons(textArea, platformName);
        platformRow.getChildren().addAll(commandField, buttonPanel);
        contentBox.getChildren().add(platformRow);
    }

    /**
     * Создаёт панель с полем ввода адреса базы данных
     * 
     * @return VBox с панелью адреса
     */
    private VBox createAddressPanel() {
        VBox addressPanel = new VBox(5);
        addressPanel.setStyle("-fx-background-color: " + AppConstants.COLOR_PANEL_BG + ";");
        addressPanel.setPadding(new Insets(5));
        //addressPanel.setAlignment(Pos.CENTER);

        // Верхняя строка с полем ввода и кнопками
        HBox inputPanel = new HBox(5);
        inputPanel.setAlignment(Pos.CENTER_LEFT);

        Label addressLabel = new Label("Адрес БД:");
        addressLabel.setStyle("-fx-font-weight: bold; -fx-font-size: 12px;");

        // historyList = FXCollections.observableArrayList(getHistoryList());
        historyManager = new HistoryManager();
        ObservableList<String> historyList = historyManager.getHistoryList();

        addressControl = new ComboBoxWithMenuButton<>(RunYBaseHelpTexts.ADDRESS_EXAMPLE_INFO, historyList,
                RunYBaseHelpTexts.BASE_CONNECTION_PROMPT);
        addressControl.setPrefHeight(30);
        addressControl.setMaxHeight(30);
        addressComboBox = addressControl.getComboBox();
        addressControl.getChoiceButton().setOnAction(e -> DatabaseSelectionDialog.show(this));

        setupAddressContextMenu();

        userCredentialsButton = UiFactory.create(RunYBaseHelpTexts.USER_BUTTON_TEXT);
        userCredentialsButton.setOnAction(e -> UserCredentialsDialog.show(this));

        // Создаём сплит-кнопку Сформировать (у кнопки будет меню)
        generateMenuButton = new SplitMenuButton();
        generateMenuButton.setText("С_формировать");
        generateMenuButton.getStyleClass().add("flat-split-button"); // см. l1c/app.css
        generateMenuButton.setMnemonicParsing(true); // для ускорителя Alt+С
        generateMenuButton.setOnAction(e -> handleGenerateCommand()); // основное действие

        // Пункт меню
        MenuItem generateByIBItem = new MenuItem("По имени базы (/IBName)");
        generateByIBItem.setOnAction(e -> handleGenerateByIB());
        generateMenuButton.getItems().add(generateByIBItem);

        // Пункт меню — формирование строки запуска без данных пользователя (/N, /P)
        MenuItem generateWithoutUserDataItem = new MenuItem("Без данных пользователя");
        generateWithoutUserDataItem.setOnAction(e -> handleGenerateCommandWithoutUserData());
        generateMenuButton.getItems().add(generateWithoutUserDataItem);

        // Пункт меню — адрес базы в виде /SСервер\База (серверная) или /FКаталог (файловая)
        MenuItem generateByShortAddressItem = new MenuItem(AppConstants.GENERATE_SHORT_ADDRESS_MENU_TEXT);
        generateByShortAddressItem.setOnAction(e -> handleGenerateByShortAddress());
        generateMenuButton.getItems().add(generateByShortAddressItem);

        // Пункт меню — формирование строки запуска с кодом разблокировки (/UC):
        // для установки соединения с базой, на которую установлена блокировка соединений
        MenuItem generateWithUnlockCodeItem = new MenuItem(AppConstants.GENERATE_UNLOCK_CODE_MENU_TEXT);
        generateWithUnlockCodeItem.setOnAction(e -> handleGenerateCommandWithUnlockCode());
        generateMenuButton.getItems().add(generateWithUnlockCodeItem);

        // Плоские пункты «Сформировать с пользователем» для текущего адреса
        refreshGenerateWithUserItems();


        String bgColor = AppConstants.COLOR_BUTTON_BG;
        // Базовые цвета передаются как looked-up цвета; вся геометрия и состояния
        // (:hover, :armed) расписаны в l1c/app.css, т.к. инлайн-стиль перекрыл бы
        // их селекторы и кнопка не реагировала бы на наведение мыши
        generateMenuButton.setStyle(String.format("""
            -btn-base-color: %1$s;     /* Цвет фона кнопки */
            -btn-border-color: %3$s;   /* Цвет рамки */
            -fx-text-base-color: %2$s; /* Цвет основного текста кнопки */
            -fx-mark-color: %2$s;      /* Цвет иконки-стрелочки */
            """, bgColor, AppConstants.COLOR_BUTTON_FG, AppConstants.COLOR_BUTTON_BORDER));

        generateMenuButton.setMinHeight(30);
        // Уменьшаем внутренние отступы text-части, чтобы кнопка не была слишком широкой
        compactSplitButtonPadding(generateMenuButton);

        inputPanel.getChildren().addAll(
                addressLabel, addressControl, userCredentialsButton, generateMenuButton);
        HBox.setHgrow(addressControl, Priority.ALWAYS);
        addressPanel.getChildren().add(inputPanel);

        addressPanel.getChildren().add(createBaseInfoPanel());

        // Настройка слушателя для отображения имени базы и заметки при изменении адреса
        addressComboBox.getEditor().textProperty().addListener((obs, oldVal, newVal) -> {
            updateUserButtonState();
            updateBaseInfoDisplay(newVal);
        });
        updateUserButtonState();
        updateBaseInfoDisplay(null);

        return addressPanel;
    }

    /**
     * Создаёт панель с именем БД и заметкой под полем адреса.
     */
    private VBox createBaseInfoPanel() {
        baseNameLabel = new Label();
        baseNameLabel.setWrapText(true);

        baseNoteLabel = new TextArea();
        baseNoteLabel.setWrapText(true);
        baseNoteLabel.setEditable(false);
        baseNoteLabel.setPrefRowCount(1);
        baseNoteLabel.setMinHeight(Region.USE_PREF_SIZE);
        baseNoteLabel.setStyle("""
                -fx-font-style: italic;
                -fx-font-size: 14px;
                -fx-text-fill: #666666;
                -fx-background: transparent;
                -fx-background-color: transparent;
                -fx-padding: 0; """);
        // 2. Полное удаление фона и отступов внутренней панели через Java API
        baseNoteLabel.skinProperty().addListener((obs, oldSkin, newSkin) -> {
            if (newSkin != null) {
                Platform.runLater(() -> {
                    // Убираем серую подложку у самого контейнера скина
                    if (newSkin.getNode() instanceof Region) {
                        ((Region) newSkin.getNode()).setBackground(javafx.scene.layout.Background.EMPTY);
                    }

                    // Находим внутренний .content, убираем сдвиг влево и очищаем его фон
                    javafx.scene.Node content = baseNoteLabel.lookup(".content");
                    if (content instanceof Region) {
                        Region contentRegion = (Region) content;
                        contentRegion.setStyle("-fx-padding: 0;");
                        contentRegion.setBackground(javafx.scene.layout.Background.EMPTY);
                    }
                });
            }
        });

        VBox infoPanel = new VBox(2, baseNameLabel, baseNoteLabel);
        infoPanel.setPadding(new Insets(5, 0, 0, 0));
        HBox.setHgrow(infoPanel, Priority.ALWAYS);
        return infoPanel;
    }

    private void setupAddressContextMenu() {
        // Пункт «Вставить» — извлекает строку подключения 1С из буфера обмена
        MenuItem pasteItem = new MenuItem("Вставить");
        pasteItem.setOnAction(e -> {
            String clipText = javafx.scene.input.Clipboard.getSystemClipboard().getString();
            if (clipText != null && !clipText.isEmpty()) {
                String extractedAddress = StringExtractor.extractConnectionString(clipText);
                if (extractedAddress != null) {
                    addressComboBox.getEditor().setText(extractedAddress);
                } else {
                    showAlert(Alert.AlertType.WARNING, "Предупреждение", "Не найден адрес базы 1С в буфере обмена!");
                }
            }
        });
        addressControl.getContextMenu().getItems().add(pasteItem);

        MenuItem pasteDirectoryItem = new MenuItem("Вставить каталог");
        pasteDirectoryItem.setOnAction(e -> {
            String clipTextDir = javafx.scene.input.Clipboard.getSystemClipboard().getString();
            if (clipTextDir != null && !clipTextDir.isEmpty()) {
                String directoryPath = StringExtractor.extractDirectoryPath(clipTextDir);
                if (directoryPath != null) {
                    // Экранируем кавычки внутри пути (заменяем " на "")
                    String escapedPath = directoryPath.replace("\"", "\"\"");
                    String connectionString = "File=\"" + escapedPath + "\"";
                    addressComboBox.getEditor().setText(connectionString);
                } else {
                    showAlert(AlertType.INFORMATION, "Внимание", "В буфере обмена не найден путь к каталогу!");
                }
            }
        });
        addressControl.getContextMenu().getItems().add(pasteDirectoryItem);

        MenuItem selectDirectoryItem = new MenuItem("Выбрать каталог");
        selectDirectoryItem.setOnAction(e -> {
            DirectoryChooser directoryChooser = new DirectoryChooser();
            directoryChooser.setTitle("Выберите каталог информационной базы");

            File selectedDirectory = directoryChooser.showDialog(addressComboBox.getScene().getWindow());
            if (selectedDirectory != null) {
                String escapedPath = selectedDirectory.getAbsolutePath().replace("\"", "\"\"");
                String connectionString = "File=\"" + escapedPath + "\"";
                addressComboBox.getEditor().setText(connectionString);
            }
        });
        addressControl.getContextMenu().getItems().add(selectDirectoryItem);

        // Добавляем пункт меню "Заметка..."
        MenuItem noteItem = new MenuItem("_Заметка...");
        // Диалоги открываем на следующем цикле событий: пока ContextMenu закрывается,
        // прямой showAndWait() из обработчика пункта меню может быть проигнорирован
        noteItem.setOnAction(e -> Platform.runLater(() -> NoteDialog.show(this)));
        addressControl.getContextMenu().getItems().add(noteItem);

        // Добавляем пункт меню "Добавить в список баз"
        MenuItem addToDatabaseItem = new MenuItem("Добавить в список баз");
        addToDatabaseItem.setOnAction(e -> addCurrentAddressToDatabaseList());
        addressControl.getContextMenu().getItems().add(addToDatabaseItem);

        MenuItem refreshDatabaseItem = new MenuItem("Обновить список баз");
        refreshDatabaseItem.setOnAction(e -> refreshDatabaseList());
        addressControl.getContextMenu().getItems().add(refreshDatabaseItem);

        addressControl.getContextMenu().getItems().add(new SeparatorMenuItem());

        MenuItem copyCredsItem = new MenuItem("Копировать учётные данные");
        copyCredsItem.setOnAction(e -> copyCredentials());

        MenuItem pasteCredsItem = new MenuItem("Вставить учётные данные");
        pasteCredsItem.setOnAction(e -> pasteCredentials());

        MenuItem savedUsersItem = new MenuItem("Скопировать из ...");
        savedUsersItem.setOnAction(e -> Platform.runLater(() -> SavedUsersDialog.show(this)));

        // Прямой пункт управления списком пользователей адреса (несколько пользователей на базу)
        MenuItem manageUsersItem = new MenuItem("Пользователи базы...");
        manageUsersItem.setOnAction(e -> Platform.runLater(() -> UserCredentialsDialog.showManager(this)));
        addressControl.getContextMenu().getItems().addAll(copyCredsItem, pasteCredsItem, savedUsersItem, manageUsersItem);
    }

    /**
     * Обновляет отображение имени БД и заметки
     */
    public void updateBaseInfoDisplay(String address) {
        if (address == null) {
            address = "";
        }

        address = address.trim();

        // Отображаем имя базы
        if (!address.isEmpty()) {
            String baseName = registeredAddressMap.get(address);
            if (baseName != null) {
                baseNameLabel.setText("📋 Информационная база: " + baseName);
                baseNameLabel.setVisible(true);

                // Также отображаем имя в ComboBox
                addressControl.setAdressIB(baseName);
            } else {
                baseNameLabel.setVisible(false);
                addressControl.setAdressIB(null);
            }

            // Отображаем заметку
            try {
                String note = historyManager.getNote(address);
                if (note != null && !note.trim().isEmpty()) {
                    // Обрезаем длинную заметку для отображения
                    String displayNote = note.length() > 120 ? note.substring(0, 120) + "..." : note;
                    baseNoteLabel.setText("📝 " + displayNote);
                    baseNoteLabel.setVisible(true);
                } else {
                    baseNoteLabel.setVisible(false);
                }
            } catch (Exception e) {
                baseNoteLabel.setVisible(false);
            }
        } else {
            baseNameLabel.setVisible(false);
            baseNoteLabel.setVisible(false);
            addressControl.setAdressIB(null);
        }
    }

    /** Показывает окно "О программе". */
    private void showAboutDialog() {
        showAlert(Alert.AlertType.INFORMATION, AppConstants.ABOUT_TITLE,
                String.format(AppConstants.ABOUT_TEXT, AppConstants.VERSION));
    }

    /**
     * Создаёт Tooltip со стандартным стилем
     */
    public Tooltip createTooltip(String text) {
        Tooltip tooltip = new Tooltip(text);
        tooltip.setStyle(AppConstants.TOOLTIP_STYLE);
        tooltip.setWrapText(true);
        return tooltip;
    }

    /**
     * Создаёт Tooltip со стандартным стилем и форматированием
     */
    private Tooltip createTooltip(String formatText, Object... args) {
        Tooltip tooltip = new Tooltip(String.format(formatText, args));
        tooltip.setStyle(AppConstants.TOOLTIP_STYLE);
        tooltip.setWrapText(true);
        return tooltip;
    }

    /**
     * Обновляет состояние кнопки пользователя:
     * userCredentialsButton — для редактирования учётных данных (открывает диалог управления).
     * <p>Вид кнопки различает три состояния: нет сохранённых пользователей,
     * один пользователь, несколько пользователей.
     */
    public void updateUserButtonState() {
        if (userCredentialsButton == null)
            return;
        String address = getCurrentAddress();
        UserCredentials cred = credentialsManager.getMain(address);
        List<UserCredentials> users = credentialsManager.getUsers(address);

        if (cred == null || cred.getUsername().isEmpty()) {
            applyUserButtonLook(AppConstants.COLOR_USER_NO_CRED, RunYBaseHelpTexts.USER_BUTTON_TEXT,
                    createTooltip(RunYBaseHelpTexts.USER_CRED_NO_CRED_TOOLTIP));
        } else if (users.size() <= 1) {
            applyUserButtonLook(AppConstants.COLOR_USER_HAS_CRED, RunYBaseHelpTexts.USER_BUTTON_TEXT,
                    createTooltip(RunYBaseHelpTexts.USER_CRED_HAS_CRED_TOOLTIP, cred.getUsername()));
        } else {
            // Несколько пользователей: количество показываем в подписи, чтобы состояние
            // было различимо не только цветом
            applyUserButtonLook(AppConstants.COLOR_USER_MULTI_CRED,
                    String.format(RunYBaseHelpTexts.USER_BUTTON_TEXT_MULTI, users.size()),
                    createTooltip(RunYBaseHelpTexts.USER_CRED_MULTI_TOOLTIP, cred.getUsername(), users.size()));
        }

        // Список пользователей адреса мог измениться — обновляем пункты попапа «Сформировать»
        refreshGenerateWithUserItems();
    }

    /**
     * Задаёт вид кнопки пользователя для одного из состояний: фон, подпись и тултип.
     *
     * @param bgColor базовый цвет фона (сохраняется в userData для эффекта наведения)
     * @param text    подпись кнопки
     * @param tooltip тултип с пояснением состояния
     */
    private void applyUserButtonLook(String bgColor, String text, Tooltip tooltip) {
        userCredentialsButton.setText(text);
        userCredentialsButton.setTooltip(tooltip);
        userCredentialsButton.setUserData(bgColor);

        // Инлайн-стиль кнопки задаёт цвет через looked-up переменную -btn-base-color
        // (см. app.css: .main-button { -fx-background-color: -btn-base-color; }).
        // UiFactory.create() записывает её как "-btn-base-color: #E6C878;" — с пробелом
        // после двоеточия, поэтому при замене значения пробелы нужно допускать.
        String currentStyle = userCredentialsButton.getStyle();
        if (currentStyle == null) {
            currentStyle = "";
        }

        String updatedStyle = currentStyle.replaceAll(
                "-btn-base-color\\s*:\\s*[^;]+", "-btn-base-color: " + bgColor);
        if (updatedStyle.equals(currentStyle)) {
            // Переменной в стиле не было (или она записана нестандартно) — добавляем её
            if (!updatedStyle.isEmpty() && !updatedStyle.trim().endsWith(";")) {
                updatedStyle += ";";
            }
            updatedStyle += "-btn-base-color: " + bgColor + ";";
        }
        userCredentialsButton.setStyle(updatedStyle);
    }

    /**
     * Перестраивает плоские пункты попапа кнопки «Сформировать» со списком
     * сохранённых пользователей текущего адреса.
     * <p>Подменю (Menu) внутри SplitMenuButton не раскрывается, поэтому
     * пользователи выводятся пунктами верхнего уровня под заголовком.
     */
    private void refreshGenerateWithUserItems() {
        if (generateMenuButton == null) {
            return;
        }

        generateMenuButton.getItems().removeAll(generateUserMenuItems);
        generateUserMenuItems.clear();

        String address = getCurrentAddress();
        if (address.isEmpty()) {
            return;
        }

        List<UserCredentials> users = credentialsManager.getUsers(address);
        if (users.isEmpty()) {
            return;
        }

        MenuItem header = new MenuItem(RunYBaseHelpTexts.GENERATE_WITH_USER_HEADER);
        header.setMnemonicParsing(false);
        header.setDisable(true);
        generateUserMenuItems.add(header);

        for (UserCredentials user : users) {
            String mark = user.isMain() ? "★ " : "  ";
            String pass = user.getPassword().isEmpty() ? RunYBaseHelpTexts.USER_NO_PASS_LABEL
                    : RunYBaseHelpTexts.USER_HAS_PASS_LABEL;
            MenuItem item = new MenuItem(mark + user.getUsername() + pass);
            item.setMnemonicParsing(false);
            final UserCredentials cred = user;
            item.setOnAction(e -> handleGenerateCommandWithUser(cred));
            generateUserMenuItems.add(item);
        }

        generateMenuButton.getItems().addAll(GENERATE_USER_ITEMS_INDEX, generateUserMenuItems);
    }

    /**
     * Формирует строку запуска с указанным пользователем (выбран из попапа кнопки).
     */
    private void handleGenerateCommandWithUser(UserCredentials user) {
        handleGenerateCommandWithUser(user, null);
    }

    /**
     * Формирует строку запуска с указанным пользователем и кодом разблокировки.
     */
    private void handleGenerateCommandWithUser(UserCredentials user, String unlockCode) {
        String text = getCurrentAddress();
        if (text.isEmpty()) {
            showAlert(Alert.AlertType.WARNING, "Предупреждение", RunYBaseHelpTexts.WARNING_NO_ADDRESS);
            return;
        }

        if (!designerRadio.isSelected() && executeProcessingCheckbox.isSelected()) {
            String processingPath = executeProcessingField.getText();
            if (processingPath == null || processingPath.trim().isEmpty()) {
                showAlert(Alert.AlertType.WARNING, "Предупреждение", "Укажите путь к внешней обработке (.epf/.erf)!");
                return;
            }
            addProcessingToHistory(processingPath);
        }

        addToHistory(text);

        outputArea86.setText("");
        outputArea.setText("");

        String escaped = text.replace("\"", "\"\"");

        boolean isDesigner = designerRadio.isSelected();
        boolean isUpdate = updateConfigRadio.isSelected();

        CommandBuilder builder86 = newCommandBuilder(getRunMode())
                .connectionString(escaped)
                .credentials(user);
        String cmd86 = builder86.platform(CommandBuilder.PATH_1CESTART_X86, CommandBuilder.ARCH_X86).build();

        CommandBuilder builder64 = newCommandBuilder(getRunMode())
                .connectionString(escaped)
                .credentials(user);
        String cmd64 = builder64.platform(CommandBuilder.PATH_1CESTART_X64, CommandBuilder.ARCH_X64).build();

        if (unlockCode != null && !unlockCode.isEmpty()) {
            cmd86 += " /UC \"" + unlockCode + "\"";
            cmd64 += " /UC \"" + unlockCode + "\"";
        }

        outputArea86.setText(cmd86);
        outputArea.setText(cmd64);

        if (debugArea != null && SHOW_DEBUG_PANEL)
            debugArea.setText("");
    }

    // -----------------------------------------------------------------
    // Работа с цветами
    // -----------------------------------------------------------------

    private void askAndRunWithCredentials(String address, String baseCommand) {
        UserCredentials cred = credentialsManager.getMain(address);
        if (cred != null && !cred.getUsername().isEmpty()) {
            Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
            alert.setTitle("Запуск с учётными данными");
            alert.setHeaderText(null);
            alert.setContentText("Запустить от имени пользователя:\n" + cred.getUsername() +
                    (cred.getPassword().isEmpty() ? "\n(без пароля)" : ""));

            alert.showAndWait().ifPresent(result -> {
                if (result == ButtonType.OK) {
                    String cmd = baseCommand;
                    cmd += " /UserName \"" + cred.getUsername() + "\"";
                    if (!cred.getPassword().isEmpty()) {
                        cmd += " /Password \"" + cred.getPassword() + "\"";
                    }
                    runCommand(cmd, "с учётными данными");
                } else {
                    runCommand(baseCommand, "");
                }
            });
        } else {
            runCommand(baseCommand, "");
        }
    }

    /**
     * Запускает стандартную программу запуска 1С (1cestart.exe)
     */
    private void launchStandard1CStart() {
        try {
            List<String> paths = new ArrayList<>();
            paths.add("C:\\Program Files\\1cv8\\common\\1cestart.exe");
            paths.add("C:\\Program Files (x86)\\1cv8\\common\\1cestart.exe");

            String foundPath = null;
            for (String path : paths) {
                if (Files.exists(Paths.get(path))) {
                    foundPath = path;
                    break;
                }
            }

            if (foundPath != null) {
                ProcessBuilder pb = new ProcessBuilder(foundPath);
                pb.start();
                showAutoClosingAlert("Стандартный запуск 1С запущен!\nПуть: " + foundPath,
                        "Запуск 1cestart", 3);
            } else {
                showAlert(Alert.AlertType.WARNING, "Предупреждение",
                        "Не найден файл 1cestart.exe!\n\nОжидаемые пути:\n" +
                                "C:\\Program Files\\1cv8\\common\\1cestart.exe\n" +
                                "C:\\Program Files (x86)\\1cv8\\common\\1cestart.exe\n\n" +
                                "Убедитесь, что 1С:Предприятие 8 установлена на компьютере.");
            }
        } catch (Exception e) {
            showAlert(Alert.AlertType.ERROR, "Ошибка",
                    "Ошибка запуска стандартного 1cestart.exe:\n" + e.getMessage());
        }
    }

    /**
     * Запускает утилиту администрирования MS SQL: SQL Server Management Studio
     * (Ssms.exe)
     */
    private void launchMsSqlAdminTool() {
        try {
            String ssmsPath = findSsmsPath();
            if (ssmsPath != null) {
                List<String> command = new ArrayList<>();
                command.add(ssmsPath);
                new ProcessBuilder(command).start();
                showAutoClosingAlert("SQL Server Management Studio запущен!\nПуть: " + ssmsPath + "\n",
                        "Запуск SSMS", 3);
            } else {
                showAlert(Alert.AlertType.ERROR, "Запуск SSMS", "Не найден путь!");
            }
        } catch (Exception e) {
            showAlert(Alert.AlertType.ERROR, "Ошибка",
                    "Ошибка запуска утилиты администрирования MS SQL:\n" + e.getMessage());
        }
    }

    /**
     * Ищет Ssms.exe в типовых местах установки SSMS. Обходятся оба каталога
     * Program Files; внутри каталога сначала берутся версии с большим номером.
     * Возвращает путь к первой найденной программе или null.
     */
    private String findSsmsPath() {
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
    private String ssmsInDirectory(File installDir) {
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
    private int versionNumberFromName(String name) {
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

    // -----------------------------------------------------------------
    // Работа с историей в XML (домашняя папка)
    // -----------------------------------------------------------------
    private void addToHistory(String address) {
        historyManager.addToHistory(address);
        addressComboBox.setValue(address);
    }

    private void addProcessingToHistory(String processingPath) {
        historyManager.addProcessingToHistory(processingPath);
        executeProcessingField.getComboBox().setValue(processingPath);
    }

    private void autoPasteFromClipboard() {
        try {
            Clipboard clipboard = Clipboard.getSystemClipboard();
            if (clipboard.hasString()) {
                String text = clipboard.getString();

                // Ищем в тексте строку подключения к 1С
                String extractedAddress = StringExtractor.extractConnectionString(text);

                if (extractedAddress != null) {
                    addressComboBox.setValue(extractedAddress);

                    // Поиск совпадения в списке зарегистрированных баз
                    try {
                        List<BaseEntry> baseEntries = DatabaseListService.loadAndSortDatabases();
                        for (BaseEntry base : baseEntries) {
                            if (base.connect != null && base.connect.equals(extractedAddress)) {
                                addressControl.setAdressIB(base.name);
                                showAlert(Alert.AlertType.INFORMATION, "Автовставка из буфера",
                                        "Обнаружен адрес базы 1С в буфере обмена!\n\nАвтоматически вставлено:\n"
                                                + extractedAddress +
                                                "\n\nНайдена база: " + base.name);
                                return;
                            }
                        }
                    } catch (Exception e) {
                        // Если не удалось загрузить список баз, просто вставляем адрес
                    }

                    showAlert(Alert.AlertType.INFORMATION, "Автовставка из буфера",
                            "Обнаружен адрес базы 1С в буфере обмена!\n\nАвтоматически вставлено:\n"
                                    + extractedAddress);
                    return;
                }
            }
            addressComboBox.setValue(null);
            addressComboBox.getEditor().setText("");
        } catch (Exception e) {
            addressComboBox.setValue(null);
            addressComboBox.getEditor().setText("");
        }
    }

    public String getCurrentAddress() {
        String text = addressComboBox.getEditor().getText();
        return text == null ? "" : text.trim();
    }

    private CommandBuilder.RunMode getRunMode() {
        if (designerRadio.isSelected())
            return CommandBuilder.RunMode.DESIGNER;
        if (updateConfigRadio.isSelected())
            return CommandBuilder.RunMode.UPDATE_CONFIG;
        if (thinRadio.isSelected())
            return CommandBuilder.RunMode.THIN_CLIENT;
        if (thickOrdinaryRadio.isSelected())
            return CommandBuilder.RunMode.THICK_ORDINARY;
        return CommandBuilder.RunMode.THICK_MANAGED;
    }

    /**
     * Создаёт построитель команд с учётом текущих опций интерфейса:
     * приоритет разрядности платформы, режим отладки, очистка кэша
     * и запуск внешней обработки.
     *
     * @param runMode режим запуска
     * @return построитель, которому осталось задать адрес базы и учётные данные
     */
    private CommandBuilder newCommandBuilder(CommandBuilder.RunMode runMode) {
        String processingPath = executeProcessingCheckbox.isSelected()
                ? executeProcessingField.getText()
                : null;

        return new CommandBuilder()
                .runMode(runMode)
                .appArchPriority(priorityPlatformCheckbox.isSelected())
                .debug(debugModeCheckbox.isSelected(), debugProtocolCombo.getValue())
                .clearCache(clearCacheCheckbox.isSelected())
                .executeProcessing(processingPath);
    }

    private void handleGenerateCommand() {
        handleGenerateCommand(true);
    }

    /**
     * Формирует строку запуска без данных пользователя (/N, /P),
     * если для текущей базы сохранены учётные данные.
     */
    private void handleGenerateCommandWithoutUserData() {
        handleGenerateCommand(false);
    }

    /**
     * Формирует строку запуска с кодом разблокировки (/UC) — для установки
     * соединения с информационной базой, на которую установлена блокировка
     * установки соединений. Не используется при работе тонкого клиента
     * через веб-сервер.
     */
    private void handleGenerateCommandWithUnlockCode() {
        TextInputDialog dialog = new TextInputDialog();
        dialog.setTitle(RunYBaseHelpTexts.UNLOCK_CODE_DIALOG_TITLE);
        dialog.setHeaderText(RunYBaseHelpTexts.UNLOCK_CODE_DIALOG_HEADER);
        dialog.setContentText(RunYBaseHelpTexts.UNLOCK_CODE_DIALOG_PROMPT);

        dialog.showAndWait().ifPresent(code -> {
            String unlockCode = code == null ? "" : code.trim();
            if (unlockCode.isEmpty()) {
                showAlert(Alert.AlertType.WARNING, "Предупреждение",
                        RunYBaseHelpTexts.WARNING_EMPTY_UNLOCK_CODE);
                return;
            }
            handleGenerateCommand(true, unlockCode);
        });
    }

    /**
     * Основное действие «Сформировать».
     *
     * @param includeCredentials включать ли сохранённые учётные данные (/N, /P) в строку запуска
     */
    private void handleGenerateCommand(boolean includeCredentials) {
        handleGenerateCommand(includeCredentials, null);
    }

    /**
     * Основное действие «Сформировать» с возможностью указать код разблокировки.
     *
     * @param includeCredentials включать ли сохранённые учётные данные (/N, /P) в строку запуска
     * @param unlockCode         код разблокировки (/UC) или null, если параметр не нужен
     */
    private void handleGenerateCommand(boolean includeCredentials, String unlockCode) {
        String text = getCurrentAddress();
        if (text.isEmpty()) {
            showAlert(Alert.AlertType.WARNING, "Предупреждение", RunYBaseHelpTexts.WARNING_NO_ADDRESS);
            return;
        }

        if (!designerRadio.isSelected() && executeProcessingCheckbox.isSelected()) {
            String processingPath = executeProcessingField.getText();
            if (processingPath == null || processingPath.trim().isEmpty()) {
                showAlert(Alert.AlertType.WARNING, "Предупреждение", "Укажите путь к внешней обработке (.bfsl)!");
                return;
            }
            addProcessingToHistory(processingPath);
        }

        UserCredentials cred = credentialsManager.getMain(text);

        // Вариант «без данных пользователя»: исключаем /N и /P из команды.
        // Если сохранённых данных нет — сообщим, что строка и так сформирована без них.
        if (!includeCredentials) {
            if (cred == null || cred.getUsername().isEmpty()) {
                showAlert(Alert.AlertType.INFORMATION, "Информация",
                        String.format(RunYBaseHelpTexts.INFO_NO_USER_DATA, text));
            }
            cred = null;
        }

        addToHistory(text);

        outputArea86.setText("");
        outputArea.setText("");

        CommandBuilder builder = newCommandBuilder(getRunMode())
                .connectionString(text)
                .credentials(cred)
                .unlockCode(unlockCode);

        String cmd86 = builder.platform(CommandBuilder.PATH_1CESTART_X86, CommandBuilder.ARCH_X86).build();
        String cmd64 = builder.platform(CommandBuilder.PATH_1CESTART_X64, CommandBuilder.ARCH_X64).build();

        outputArea86.setText(cmd86);
        outputArea.setText(cmd64);

        if (debugArea != null && SHOW_DEBUG_PANEL)
            debugArea.setText("");
    }

    /**
     * Формирует команду запуска по имени информационной базы (/IBName)
     */
    private void handleGenerateByIB() {
        String baseAddress = getCurrentAddress();
        if (baseAddress.isEmpty()) {
            showAlert(Alert.AlertType.WARNING, "Предупреждение", "Введите имя информационной базы!");
            return;
        }

        try {
            List<BaseEntry> allBases = DatabaseListService.loadAndSortDatabases();

            // Ищем все базы с указанным адресом
            List<BaseEntry> matches = new ArrayList<>();
            for (BaseEntry entry : allBases) {
                if (entry.connect != null && entry.connect.equals(baseAddress)) {
                    matches.add(entry);
                }
            }

            if (matches.isEmpty()) {
                showAlert(Alert.AlertType.WARNING, "Предупреждение",
                        "Информационная база с адресом «" + baseAddress + "» не найдена в списке!");
                return;
            }

            if (matches.size() > 1) {
                StringBuilder msg = new StringBuilder();
                msg.append("Найдено ").append(matches.size()).append(" баз с адресом «").append(baseAddress).append("»:\n\n");
                for (int i = 0; i < matches.size(); i++) {
                    msg.append(i + 1).append(". ").append(matches.get(i).name).append("\n");
                    msg.append("   Адрес: ").append(matches.get(i).connect).append("\n\n");
                }
                msg.append("Уточните имя базы или используйте адрес напрямую.");
                showAlert(Alert.AlertType.ERROR, "Ошибка", msg.toString());
                return;
            }

        // Одна база найдена — проверяем, уникально ли её имя
        String foundName = matches.get(0).name;
        List<BaseEntry> sameNameBases = new ArrayList<>();
        for (BaseEntry entry : allBases) {
            if (entry.name != null && entry.name.equals(foundName)) {
                sameNameBases.add(entry);
            }
        }

        if (sameNameBases.size() > 1) {
            // Хотя 1С скорее всего выдаст ошибку не будем ограничивать пользователя, пусть стрка все таки сформируется 
            StringBuilder msg = new StringBuilder();
            msg.append("Имя базы «").append(foundName).append("» не уникально.\n")
               .append("Найдено ").append(sameNameBases.size()).append(" баз с таким именем:\n\n");
            for (int i = 0; i < sameNameBases.size(); i++) {
                msg.append(i + 1).append(". ").append(sameNameBases.get(i).name).append("\n");
                msg.append("   Адрес: ").append(sameNameBases.get(i).connect).append("\n\n");
            }
            msg.append("Запуск по /IBName невозможен: 1С выдаст ошибку при неоднозначном имени.");
            showAlert(Alert.AlertType.INFORMATION, "Ошибка", msg.toString());
            //return;
        }
            // Имя базы найдено — формируем команду с /IBName
            BaseEntry base = matches.get(0);
            outputArea86.setText("");
            outputArea.setText("");

            UserCredentials cred = credentialsManager.getMain(base.connect);

            CommandBuilder builder = newCommandBuilder(getRunMode())
                    .ibName(base.name)
                    .credentials(cred);

            String cmd86 = builder.platform(CommandBuilder.PATH_1CESTART_X86, CommandBuilder.ARCH_X86).build();
            String cmd64 = builder.platform(CommandBuilder.PATH_1CESTART_X64, CommandBuilder.ARCH_X64).build();

            outputArea86.setText(cmd86);
            outputArea.setText(cmd64);

            showAutoClosingAlert("Команда сформирована по имени базы «" + base.name + "»", "Готово", 2);

        } catch (Exception e) {
            showAlert(Alert.AlertType.ERROR, "Ошибка",
                    "Ошибка при поиске базы:\n" + e.getMessage());
        }
    }
    /**
     * Формирует команду запуска с кратким указанием адреса базы:
     * - /S "сервер\база" — для серверной базы;
     * - /F "каталог"     — для файловой базы (путь без имени файла 1Cv8.1CD).
     * Тип базы и адрес определяются по содержимому поля адреса.
     */
    private void handleGenerateByShortAddress() {
        String text = getCurrentAddress();
        if (text.isEmpty()) {
            showAlert(Alert.AlertType.WARNING, "Предупреждение", RunYBaseHelpTexts.WARNING_NO_ADDRESS);
            return;
        }

        String addressParam = CommandBuilder.shortAddressParam(text);
        if (addressParam == null) {
            showAlert(Alert.AlertType.WARNING, "Предупреждение",
                    AppConstants.SHORT_ADDRESS_NOT_RECOGNIZED_WARNING);
            return;
        }

        // Учётные данные ищутся по исходному адресу, как в основном режиме
        UserCredentials cred = credentialsManager.getMain(text);

        addToHistory(text);

        outputArea86.setText("");
        outputArea.setText("");

        CommandBuilder builder = newCommandBuilder(getRunMode())
                .address(addressParam)
                .credentials(cred);

        String cmd86 = builder.platform(CommandBuilder.PATH_1CESTART_X86, CommandBuilder.ARCH_X86).build();
        String cmd64 = builder.platform(CommandBuilder.PATH_1CESTART_X64, CommandBuilder.ARCH_X64).build();

        outputArea86.setText(cmd86);
        outputArea.setText(cmd64);

        showAutoClosingAlert("Адрес указан как «" + addressParam + "»", "Готово", 2);
    }

    /**
     * Параметры командной строки 1С, после которых идёт значение.
     * Значения пропускаются при разборе, чтобы имя базы, совпадающее
     * с DESIGNER/ENTERPRISE, не было принято за режим запуска.
     */
    private static final java.util.Set<String> MODE_VALUE_PARAMS = new java.util.HashSet<>(
            java.util.Arrays.asList("/IBCONNECTIONSTRING", "/IBNAME", "/N", "/P", "/EXECUTE",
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
    private String getRunModeFromCommand(String command) {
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
    private String extractBaseFromCommand(String command) {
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
    private String extractQuotedAfter(String command, String param) {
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

    /**
     * Обновляет заголовок блока команд — извлекает базу и режим из строки команды.
     * Если команда пуста — возвращается исходный заголовок без сведений о базе и режиме.
     */
    private void updatePlatformCommandLabel(String platform, String command) {
        boolean is86 = "x86".equals(platform);
        Label targetBaseBadge = is86 ? baseBadge86 : baseBadge64;
        Label targetModeBadge = is86 ? modeBadge86 : modeBadge64;
        if (targetBaseBadge == null || targetModeBadge == null)
            return;

        String base = "";
        String mode = "";
        if (command != null && !command.trim().isEmpty()) {
            base = extractBaseFromCommand(command);
            if (base.isEmpty())
                base = getCurrentAddress();
            mode = getRunModeFromCommand(command);
            if (mode.isEmpty())
                mode = AppConstants.MODE_NOT_SPECIFIED;
        }

        // Обновляем бейджи только если текст изменился
        String newBaseText = base.isEmpty() ? "" : "База: " + base;
        if (!newBaseText.equals(targetBaseBadge.getText())) {
            targetBaseBadge.setText(newBaseText);
            targetBaseBadge.setVisible(!base.isEmpty());
            targetBaseBadge.setManaged(!base.isEmpty());
        }

        String newModeText = mode.isEmpty() ? AppConstants.MODE_NOT_SPECIFIED : mode;
        if (!newModeText.equals(targetModeBadge.getText())) {
            targetModeBadge.setText(newModeText);
            targetModeBadge.setVisible(true);
            targetModeBadge.setManaged(true);
        }
    }

    private void runCommand(String command, String platform) {
        if (command == null || command.isEmpty()) {
            showAlert(Alert.AlertType.ERROR, "Ошибка", "Нет команды для запуска!");
            return;
        }
        // Режим определяется по самой команде, а не по выбранным радиокнопкам
        String mode = getRunModeFromCommand(command);
        if (mode.isEmpty())
            mode = "Клиент 1С";
        if (SHOW_DEBUG_PANEL && debugArea != null) {
            debugArea.appendText("=== Запуск (" + platform + ") ===\nКоманда: " + command + "\n");
        }
        try {
            // Команда отдаётся целиком в cmd.exe, а не списком разобранных аргументов:
            // JDK не экранирует кавычки внутри аргумента, поэтому адрес базы
            // дошёл бы до 1С без вложенных кавычек (см. CommandBuilder.toProcessCommand).
            List<String> args = CommandBuilder.toProcessCommand(command);
            ProcessBuilder pb = new ProcessBuilder(args);
            pb.redirectErrorStream(true);
            Process process = pb.start();

            BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
            StringBuilder output = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null)
                output.append(line).append("\n");

            boolean finished = process.waitFor(3, java.util.concurrent.TimeUnit.SECONDS);

            if (finished) {
                int code = process.exitValue();
                if (code == 0) {
                    if (SHOW_RUN_MESSAGE) {
                        showAutoClosingAlert(
                                mode + " успешно запущен!\nИнформационная база: " + getCurrentAddress() + "\nПлатформа: " + platform,
                                "Запуск 1С", 5);
                    }
                } else {
                    // Вывод процесса полезен: cmd.exe пишет в него текст ошибки,
                    // например когда путь к платформе указан неверно.
                    String processOutput = output.toString().trim();
                    showAlert(Alert.AlertType.ERROR, "Ошибка", "Ошибка запуска " + mode + "!\nКод: " + code
                            + (processOutput.isEmpty() ? "" : "\n\nВывод процесса:\n" + processOutput));
                }
            } else {
                if (SHOW_RUN_MESSAGE) {
                    showAutoClosingAlert(mode + " запущен (фоновый процесс).\nИнформационная база: " + getCurrentAddress(),
                            "Запуск 1С", 5);
                }
            }
            if (SHOW_DEBUG_PANEL && debugArea != null)
                debugArea.appendText("=== Конец запуска ===\n\n");
        } catch (Exception e) {
            showAlert(Alert.AlertType.ERROR, "Ошибка", "Ошибка запуска: " + e.getMessage());
            if (SHOW_DEBUG_PANEL && debugArea != null)
                debugArea.appendText("Исключение: " + e + "\n");
        }
    }

    /**
     * Показывает короткое уведомление в правом нижнем углу главного окна.
     * Popup вместо Alert: уведомление немодальное, не перехватывает фокус
     * и закрывается само по истечении delaySeconds (или по клику).
     */
    public void showAutoClosingAlert(String message, String title, int delaySeconds) {
        showAutoClosingAlert(message, title, delaySeconds, null);
    }

    /**
     * Показывает короткое уведомление в правом нижнем углу указанного окна.
     * Нужно, когда действие выполнено из дочернего окна (например, копирование
     * из окна истории) — иначе уведомление появляется за активным окном
     * и пользователь не видит подтверждения.
     *
     * @param owner окно, относительно которого позиционируется уведомление;
     *              null — главное окно приложения
     */
    public void showAutoClosingAlert(String message, String title, int delaySeconds, Window owner) {
        Window anchor = (owner != null) ? owner : mainStage;
        if (anchor == null) {
            return;
        }

        // Прежнее уведомление скрываем, иначе они накладываются друг на друга
        if (activePopup != null && activePopup.isShowing()) {
            activePopup.hide();
        }

        Label titleLabel = new Label(title);
        titleLabel.setStyle("-fx-font-weight: bold; -fx-font-size: 12px; -fx-text-fill: " + AppConstants.COLOR_TEXT_FG + ";");

        Label textLabel = new Label(message);
        textLabel.setWrapText(true);
        textLabel.setMaxWidth(420);
        textLabel.setStyle("-fx-font-size: 12px; -fx-text-fill: " + AppConstants.COLOR_TEXT_FG + ";");

        Label countdownLabel = new Label();
        countdownLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: " + AppConstants.COLOR_ACCENT + ";");

        HBox header = new HBox(10, titleLabel, countdownLabel);
        header.setAlignment(Pos.BASELINE_LEFT);

        VBox content = new VBox(4, header, textLabel);
        content.setPadding(new Insets(8, 12, 8, 12));
        content.setStyle("-fx-background-color: " + AppConstants.COLOR_HIGHLIGHT_BG
                + "; -fx-border-color: " + AppConstants.COLOR_BUTTON_BORDER
                + "; -fx-border-radius: 4px; -fx-background-radius: 4px;");

        Popup popup = new Popup();
        popup.getContent().add(content);
        // Клик по уведомлению закрывает его досрочно
        content.setOnMouseClicked(e -> popup.hide());
        activePopup = popup;

        // #region Обратный отсчёт в заголовке: оставшиеся секунды до автозакрытия
        final int[] remaining = {Math.max(1, delaySeconds)};
        countdownLabel.setText("(" + remaining[0] + ")");

        Timeline countdown = new Timeline(new KeyFrame(Duration.seconds(1), e -> {
            remaining[0]--;
            if (remaining[0] <= 0) {
                popup.hide();
            } else {
                countdownLabel.setText("(" + remaining[0] + ")");
            }
        }));
        countdown.setCycleCount(remaining[0]);
        // Останавливаем таймер, если уведомление закрыл пользователь (клик)
        popup.setOnHidden(e -> {
            countdown.stop();
            if (activePopup == popup) {
                activePopup = null;
            }
        });
        // #endregion

        // Размеры нужны до показа, иначе уведомление мелькнет в левом верхнем углу
        content.applyCss();
        content.autosize();

        // Окно могло быть свёрнуто/не иметь размеров — берём координаты экрана
        double anchorRight = anchor.getX() + Math.max(anchor.getWidth(), 0);
        double anchorBottom = anchor.getY() + Math.max(anchor.getHeight(), 0);
        if (anchor.getWidth() <= 0 || anchor.getHeight() <= 0) {
            javafx.geometry.Rectangle2D vb = Screen.getPrimary().getVisualBounds();
            anchorRight = vb.getMaxX();
            anchorBottom = vb.getMaxY();
        }
        double x = anchorRight - content.getWidth() - 20;
        double y = anchorBottom - content.getHeight() - 20;
        popup.show(anchor, x, y);
        countdown.play();
    }

    /**
     * Назначает полю ввода стандартное контекстное меню редактирования
     * ("Вставить", "Вырезать", "Копировать", "Выделить всё").
     * Без него у TextInputControl меню по умолчанию отсутствует.
     */
    private void installStandardEditContextMenu(TextInputControl control) {
        ContextMenu menu = new ContextMenu();
        MenuItem paste = new MenuItem("Вставить");
        paste.setOnAction(e -> control.paste());
        paste.setAccelerator(KeyCombination.keyCombination("Shortcut+V"));
        MenuItem cut = new MenuItem("Вырезать");
        cut.setOnAction(e -> control.cut());
        cut.setAccelerator(KeyCombination.keyCombination("Shortcut+X"));
        MenuItem copy = new MenuItem("Копировать");
        copy.setOnAction(e -> control.copy());
        copy.setAccelerator(KeyCombination.keyCombination("Shortcut+C"));
        MenuItem selectAll = new MenuItem("Выделить всё");
        selectAll.setOnAction(e -> control.selectAll());
        selectAll.setAccelerator(KeyCombination.keyCombination("Shortcut+A"));
        menu.getItems().addAll(paste, cut, copy, new javafx.scene.control.SeparatorMenuItem(), selectAll);
        control.setContextMenu(menu);
    }

    /**
     * Копирует текст в буфер обмена, показывает подтверждение
     * относительно главного окна.
     */
    private void copyToClipboard(String text) {
        copyToClipboard(text, null);
    }

    /**
     * Копирует текст в буфер обмена и показывает подтверждение
     * относительно указанного окна.
     *
     * @param owner окно-владелец уведомления (null — главное окно)
     */
    public void copyToClipboard(String text, Window owner) {
        if (text == null || text.isEmpty()) {
            return;
        }
        try {
            ClipboardContent content = new ClipboardContent();
            content.putString(text);
            Clipboard.getSystemClipboard().setContent(content);
            showAutoClosingAlert("Скопировано в буфер обмена", "Копирование", 2, owner);
        } catch (Exception e) {
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setTitle("Ошибка");
            alert.setHeaderText(null);
            alert.setContentText("Не удалось скопировать текст:\n" + e.getMessage());
            Stage ownerStage = (owner instanceof Stage) ? (Stage) owner : mainStage;
            if (ownerStage != null) {
                alert.initOwner(ownerStage);
            }
            alert.showAndWait();
        }
    }


    // -----------------------------------------------------------------
    // Доступ для классов-диалогов
    // -----------------------------------------------------------------

    public CredentialsManager getCredentialsManager() {
        return credentialsManager;
    }

    public HistoryManager getHistoryManager() {
        return historyManager;
    }

    public Stage getMainStage() {
        return mainStage;
    }

    public Map<String, String> getRegisteredAddressMap() {
        return registeredAddressMap;
    }

    /**
     * Делает переданную базу текущей в интерфейсе: подставляет строку
     * подключения в поле адреса, показывает имя базы и обновляет состояние
     * кнопки «Пользователь».
     *
     * Источник данных не важен — это может быть выбор из стандартного списка
     * баз 1С, ответ внешнего сервиса, буфер обмена или восстановление
     * последней базы при старте.
     *
     * @param connection строка подключения к базе
     * @param name       имя базы для отображения
     */
    public void setCurrentDatabase(String connection, String name) {
        addressComboBox.setValue(connection);
        addressControl.setAdressIB(name);
        updateUserButtonState();
    }

    /**
     * Показывает модальное окно. Безопасен для вызова из любого потока:
     * если вызов пришёл не из потока JavaFX, окно ставится в очередь Platform.runLater.
     */
    public static void showAlert(Alert.AlertType type, String title, String message) {
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> showAlert(type, title, message));
            return;
        }

        Alert alert = new Alert(type);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }
}



