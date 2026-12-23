package l1c.dialogs;

import java.net.URL;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;

import javafx.application.Platform;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Modality;
import javafx.stage.Stage;
import l1c.UiFactory;
import l1c.HistoryListCell;
import l1c.HistoryManager;
import l1c.RunYBase;
import l1c.service.CommandParams;
import l1c.service.CommandParams.ParamChip;

/**
 * Полноценное окно истории команд для выбранной платформы.
 *
 * <p>Строка списка — карточка ({@link HistoryListCell}): имя базы, бейдж режима,
 * комментарий-акцент и чипы значимых параметров. Полная команда запуска показана
 * в панели деталей под списком, а отличия от предыдущей выбранной строки
 * подсвечиваются цветом. Есть поиск, фильтр по режиму, фильтры «с комментарием»
 * и «избранные», сортировка по дате/базе/режиму.
 *
 * <p>Пароль {@code /P} маскируется во всех отображаемых текстах (чипы, панель
 * деталей, подсказки); реальная команда целиком попадает только в буфер обмена.
 */
public final class CommandHistoryDialog {

    /** Пункт фильтра режима «показать все». */
    private static final String ALL_MODES = "Все режимы";

    /** Пункты сортировки. */
    private static final String SORT_BY_DATE = "Дата (новые сверху)";
    private static final String SORT_BY_BASE = "Имя базы";
    private static final String SORT_BY_MODE = "Режим";

    /** Число строк полной команды в свёрнутом виде (панель деталей). */
    private static final int COLLAPSED_COMMAND_ROWS = 3;
    /** Число строк полной команды в развёрнутом виде. */
    private static final int EXPANDED_COMMAND_ROWS = 12;

    private CommandHistoryDialog() {
    }

    public static void show(RunYBase owner, String platform, TextArea textArea) {
        Stage historyStage = new Stage();
        historyStage.initModality(Modality.APPLICATION_MODAL);
        historyStage.initOwner(owner.getMainStage());
        historyStage.setTitle("История команд — " + platform);
        historyStage.setResizable(true);
        historyStage.setMinWidth(800);

        HistoryManager historyManager = owner.getHistoryManager();
        ObservableList<HistoryManager.CommandEntry> source = historyManager.getCommandHistoryList(platform);

        // Фильтрация и сортировка поверх исходного списка истории (формат данных не меняется)
        FilteredList<HistoryManager.CommandEntry> filtered = new FilteredList<>(source, e -> true);
        SortedList<HistoryManager.CommandEntry> sorted = new SortedList<>(filtered);
        sorted.setComparator(comparatorFor(SORT_BY_DATE));

        ListView<HistoryManager.CommandEntry> historyListView = new ListView<>(sorted);
        historyListView.getStyleClass().add("history-list");
        historyListView.setCellFactory(lv -> new HistoryListCell(
                entry -> toggleFavorite(owner, historyListView, platform, entry, () -> lv.refresh())));
        historyListView.setPrefHeight(280);
        VBox.setVgrow(historyListView, Priority.ALWAYS);

        // ===================== Панель инструментов =====================
        TextField searchField = new TextField();
        searchField.setPromptText("Поиск… (Ctrl+F)");
        searchField.setTooltip(owner.createTooltip("Поиск: база, комментарий, параметры (Ctrl+F)"));
        searchField.setMinWidth(120);
        searchField.setPrefWidth(220);

        ComboBox<String> modeFilter = new ComboBox<>();
        modeFilter.getItems().add(ALL_MODES);
        modeFilter.getItems().addAll(distinctModes(source));
        modeFilter.setValue(ALL_MODES);
        modeFilter.setMinWidth(100);
        modeFilter.setPrefWidth(150);

        CheckBox commentOnly = new CheckBox("С комментарием");
        CheckBox favoriteOnly = new CheckBox("Избранные");

        ComboBox<String> sortCombo = new ComboBox<>();
        sortCombo.getItems().addAll(SORT_BY_DATE, SORT_BY_BASE, SORT_BY_MODE);
        sortCombo.setValue(SORT_BY_DATE);
        sortCombo.setMinWidth(130);
        sortCombo.setPrefWidth(180);

        // Группы элементов с тонкими вертикальными разделителями между ними
        HBox modeGroup = new HBox(6, toolbarLabel("Режим:"), modeFilter);
        modeGroup.setAlignment(Pos.CENTER_LEFT);
        HBox flagGroup = new HBox(10, commentOnly, favoriteOnly);
        flagGroup.setAlignment(Pos.CENTER_LEFT);
        HBox sortGroup = new HBox(6, toolbarLabel("Сортировка:"), sortCombo);
        sortGroup.setAlignment(Pos.CENTER_LEFT);

        HBox toolbar = new HBox(8,
                searchField, verticalSeparator(),
                modeGroup, verticalSeparator(),
                flagGroup, verticalSeparator(),
                sortGroup);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.getStyleClass().add("history-toolbar");

        // Обновление предиката фильтрации по любому изменению условий
        Runnable applyFilter = () -> filtered.setPredicate(buildPredicate(
                searchField.getText(), modeFilter.getValue(),
                commentOnly.isSelected(), favoriteOnly.isSelected()));
        searchField.textProperty().addListener((o, a, b) -> applyFilter.run());
        modeFilter.valueProperty().addListener((o, a, b) -> applyFilter.run());
        commentOnly.selectedProperty().addListener((o, a, b) -> applyFilter.run());
        favoriteOnly.selectedProperty().addListener((o, a, b) -> applyFilter.run());
        sortCombo.valueProperty().addListener((o, a, b) -> sorted.setComparator(comparatorFor(b)));

        // ===================== Панель деталей =====================
        FlowPane detailChips = new FlowPane(6, 6);
        Label diffHint = new Label();
        diffHint.getStyleClass().add("detail-diff-hint");
        diffHint.setWrapText(true);

        TextArea fullCommand = new TextArea();
        fullCommand.setEditable(false);
        fullCommand.setWrapText(true);
        fullCommand.setPrefRowCount(COLLAPSED_COMMAND_ROWS);
        fullCommand.setFocusTraversable(false);
        fullCommand.getStyleClass().add("detail-command");

        // Кнопка развёртывания длинной команды: 3 строки ↔ развёрнутый вид
        Button expandButton = new Button("Показать полностью");
        expandButton.getStyleClass().add("detail-expand-button");
        expandButton.setFocusTraversable(false);
        expandButton.setOnAction(e -> {
            boolean expanded = fullCommand.getPrefRowCount() > COLLAPSED_COMMAND_ROWS;
            fullCommand.setPrefRowCount(expanded ? COLLAPSED_COMMAND_ROWS : EXPANDED_COMMAND_ROWS);
            expandButton.setText(expanded ? "Показать полностью" : "Свернуть");
        });
        HBox commandFooter = new HBox(expandButton);
        commandFooter.setAlignment(Pos.CENTER_RIGHT);

        Label detailTitle = new Label("Детали команды");
        detailTitle.getStyleClass().add("detail-title");
        VBox detailPanel = new VBox(4, detailTitle, diffHint, detailChips, fullCommand, commandFooter);
        detailPanel.getStyleClass().add("detail-panel");

        // Отличия считаем относительно предыдущей выбранной строки
        final HistoryManager.CommandEntry[] previous = new HistoryManager.CommandEntry[1];
        historyListView.getSelectionModel().selectedItemProperty().addListener((obs, old, selected) -> {
            updateDetail(detailChips, diffHint, fullCommand, selected, previous[0]);
            previous[0] = selected;
        });

        // ===================== Контекстное меню =====================
        MenuItem selectItem = new MenuItem("Выбрать");
        MenuItem copyItem = new MenuItem("Копировать команду");
        MenuItem commentItem = new MenuItem("Редактировать комментарий");
        MenuItem favoriteItem = new MenuItem("В избранное");
        MenuItem deleteItem = new MenuItem("Удалить");
        ContextMenu contextMenu = new ContextMenu(selectItem, copyItem, commentItem, favoriteItem, deleteItem);
        contextMenu.setOnShowing(e -> {
            HistoryManager.CommandEntry selected = historyListView.getSelectionModel().getSelectedItem();
            boolean hasSelection = selected != null;
            favoriteItem.setText(hasSelection && selected.favorite ? "Убрать из избранного" : "В избранное");
            selectItem.setDisable(!hasSelection);
            copyItem.setDisable(!hasSelection);
            favoriteItem.setDisable(!hasSelection);
            deleteItem.setDisable(!hasSelection);
            commentItem.setDisable(!hasSelection || !selected.favorite);
        });
        historyListView.setContextMenu(contextMenu);

        // Действие «вставить выбранную команду и закрыть»
        Runnable selectAction = () -> {
            HistoryManager.CommandEntry selected = historyListView.getSelectionModel().getSelectedItem();
            if (selected != null && selected.command != null && !selected.command.isEmpty()) {
                textArea.setText(selected.command);
                historyStage.close();
            } else {
                owner.getNotificationService().showAlert(Alert.AlertType.WARNING, "Предупреждение", "Выберите команду!");
            }
        };
        // Копирование реальной команды (пароль нужен для запуска) — в буфер обмена
        Runnable copyAction = () -> {
            HistoryManager.CommandEntry selected = historyListView.getSelectionModel().getSelectedItem();
            if (selected != null && selected.command != null && !selected.command.isEmpty()) {
                owner.getClipboardService().copyToClipboard(selected.command, historyStage);
            } else {
                owner.getNotificationService().showAlert(Alert.AlertType.WARNING, "Предупреждение", "Выберите команду для копирования!");
            }
        };
        // Обновление после правок: перечитать предикат и перерисовать строки
        Runnable refreshAll = () -> {
            applyFilter.run();
            historyListView.refresh();
        };
        Runnable commentAction = () -> editFavoriteComment(owner, historyListView, platform, refreshAll);
        Runnable deleteAction = () -> {
            HistoryManager.CommandEntry selected = historyListView.getSelectionModel().getSelectedItem();
            if (selected == null) return;
            String baseName = CommandParams.extractBaseName(selected.command);
            String name = baseName.isEmpty() ? "выбранную команду" : "команду базы «" + baseName + "»";
            if (confirm(owner, "Удаление команды", "Удалить " + name + " из истории?")) {
                historyManager.removeCommand(platform, selected.command);
                historyListView.getSelectionModel().clearSelection();
                refreshAll.run();
            }
        };

        selectItem.setOnAction(e -> selectAction.run());
        copyItem.setOnAction(e -> copyAction.run());
        commentItem.setOnAction(e -> commentAction.run());
        favoriteItem.setOnAction(e -> toggleFavorite(owner, historyListView, platform,
                historyListView.getSelectionModel().getSelectedItem(), refreshAll));
        deleteItem.setOnAction(e -> deleteAction.run());

        // ===================== Панель кнопок =====================
        Button selectButton = UiFactory.createDialogConfirmButton("В_ыбрать");
        selectButton.setTooltip(owner.createTooltip("Вставить выбранную команду в поле вывода и закрыть окно (Enter)"));
        selectButton.setOnAction(e -> selectAction.run());

        Button copyButton = UiFactory.createDialogButton("Копировать");
        copyButton.setTooltip(owner.createTooltip("Скопировать выбранную команду в буфер обмена"));
        copyButton.setOnAction(e -> copyAction.run());

        Button commentButton = UiFactory.createDialogButton("Комментарий…");
        commentButton.setTooltip(owner.createTooltip("Изменить комментарий к избранной команде (F2)"));
        commentButton.setOnAction(e -> commentAction.run());

        Button closeButton = UiFactory.createDialogButton("Закрыть");
        closeButton.setOnAction(e -> historyStage.close());

        HBox buttonPanel = new HBox(10, selectButton, copyButton, commentButton, closeButton);
        buttonPanel.setAlignment(Pos.CENTER);
        buttonPanel.setPadding(new Insets(10, 0, 0, 0));

        // ===================== Компоновка =====================
        VBox mainBox = new VBox(10, toolbar, historyListView, detailPanel);
        BorderPane pane = new BorderPane();
        pane.setCenter(mainBox);
        pane.setBottom(buttonPanel);
        pane.setPadding(new Insets(12));
        pane.getStyleClass().add("history-dialog-root");

        Scene scene = new Scene(pane, 900, 560);
        scene.setFill(Color.WHITE);
        // Стили строк-карточек живут в app.css — подключаем их к сцене диалога
        URL css = CommandHistoryDialog.class.getResource("/l1c/app.css");
        if (css != null) {
            scene.getStylesheets().add(css.toExternalForm());
        }
        historyStage.setScene(scene);

        // Двойной клик — выбрать команду и закрыть окно
        historyListView.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                selectAction.run();
            }
        });

        // Enter — выбрать, Esc — закрыть
        historyListView.addEventHandler(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ENTER && !e.isControlDown()) {
                e.consume();
                selectAction.run();
            } else if (e.getCode() == KeyCode.ESCAPE) {
                e.consume();
                historyStage.close();
            }
        });

        scene.addEventHandler(KeyEvent.KEY_PRESSED, e -> {
            switch (e.getCode()) {
                case ESCAPE -> {
                    e.consume();
                    historyStage.close();
                }
                case ENTER -> {
                    if (e.isControlDown()) {
                        e.consume();
                        selectAction.run();
                    }
                }
                case F -> {
                    if (e.isControlDown()) {
                        e.consume();
                        searchField.requestFocus();
                        searchField.selectAll();
                    }
                }
                case D -> {
                    if (e.isControlDown()) {
                        e.consume();
                        toggleFavorite(owner, historyListView, platform,
                                historyListView.getSelectionModel().getSelectedItem(), refreshAll);
                    }
                }
                case F2 -> {
                    e.consume();
                    commentButton.fire();
                }
                default -> {
                    // остальные клавиши обрабатываются штатно
                }
            }
        });

        historyStage.show();

        historyListView.setFocusTraversable(true);
        Platform.runLater(() -> {
            if (!sorted.isEmpty()) {
                historyListView.getSelectionModel().selectFirst();
            }
            historyListView.requestFocus();
        });
    }

    /**
     * Обновляет панель деталей: чипы выбранной команды с подсветкой отличий,
     * подсказку об отличиях и полную команду (пароль маскирован).
     *
     * @param reference команда, с которой сравниваем (обычно предыдущая выбранная)
     */
    private static void updateDetail(FlowPane chipsPane, Label diffHint, TextArea fullCommand,
                                     HistoryManager.CommandEntry selected, HistoryManager.CommandEntry reference) {
        chipsPane.getChildren().clear();
        diffHint.getStyleClass().remove("detail-diff-hint-active");
        if (selected == null) {
            diffHint.setText("Выберите строку, чтобы увидеть полную команду и её отличия");
            fullCommand.setText("");
            return;
        }

        boolean hasReference = reference != null && reference != selected;
        Set<String> diffKeys = hasReference
                ? CommandParams.diffChipKeys(selected.command, reference.command)
                : Set.of();

        // Чипы выбранной команды; отличающиеся от предыдущей строки подсвечиваются
        List<ParamChip> chips = CommandParams.extractChips(selected.command);
        for (ParamChip chip : chips) {
            Label chipLabel = UiFactory.createParamChip(chip);
            if (diffKeys.contains(chip.key())) {
                chipLabel.getStyleClass().add("param-chip-diff");
            }
            chipsPane.getChildren().add(chipLabel);
        }

        // Человекочитаемое описание отличий от предыдущей выбранной строки
        if (hasReference) {
            List<String> diffs = CommandParams.describeDiff(selected.command, reference.command);
            if (diffs.isEmpty()) {
                diffHint.setText("Отличий по параметрам от предыдущей строки нет");
            } else {
                diffHint.setText("Отличия от предыдущей: " + String.join("; ", diffs));
                diffHint.getStyleClass().add("detail-diff-hint-active");
            }
        } else {
            diffHint.setText("Выберите другую строку, чтобы увидеть отличия по параметрам");
        }

        fullCommand.setText(CommandParams.maskPassword(selected.command));
    }

    /** Компаратор сортировки: избранное всегда сверху, затем по выбранному ключу и дате. */
    private static Comparator<HistoryManager.CommandEntry> comparatorFor(String sort) {
        Comparator<HistoryManager.CommandEntry> byFavorite = Comparator.comparing((HistoryManager.CommandEntry e) -> !e.favorite);
        Comparator<HistoryManager.CommandEntry> byDate = Comparator
                .comparingLong((HistoryManager.CommandEntry e) -> e.lastUsed).reversed();

        if (SORT_BY_BASE.equals(sort)) {
            return byFavorite
                    .thenComparing(e -> CommandParams.extractBaseName(e.command), String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(byDate);
        }
        if (SORT_BY_MODE.equals(sort)) {
            return byFavorite
                    .thenComparing(e -> e.runMode == null ? "" : e.runMode, String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(byDate);
        }
        return byFavorite.thenComparing(byDate);
    }

    /** Строит предикат фильтрации по строке поиска, режиму и переключателям. */
    private static Predicate<HistoryManager.CommandEntry> buildPredicate(String query, String mode,
                                                                         boolean commentOnly, boolean favoriteOnly) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        boolean modeAll = mode == null || mode.isEmpty() || ALL_MODES.equals(mode);
        return entry -> {
            if (favoriteOnly && !entry.favorite) {
                return false;
            }
            if (commentOnly && (entry.comment == null || entry.comment.trim().isEmpty())) {
                return false;
            }
            if (!modeAll && !mode.equals(entry.runMode)) {
                return false;
            }
            return q.isEmpty() || matchesQuery(entry, q);
        };
    }

    /**
     * Проверяет, встречается ли запрос в имени базы, комментарии или чипах параметров.
     * Сырая строка команды не сканируется — чтобы пароль не участвовал в поиске.
     */
    private static boolean matchesQuery(HistoryManager.CommandEntry entry, String q) {
        if (CommandParams.extractBaseName(entry.command).toLowerCase(Locale.ROOT).contains(q)) {
            return true;
        }
        if (entry.comment != null && entry.comment.toLowerCase(Locale.ROOT).contains(q)) {
            return true;
        }
        for (ParamChip chip : CommandParams.extractChips(entry.command)) {
            if (chip.display().toLowerCase(Locale.ROOT).contains(q)) {
                return true;
            }
        }
        return false;
    }

    /** Список уникальных непустых режимов запуска, встречающихся в истории. */
    private static List<String> distinctModes(ObservableList<HistoryManager.CommandEntry> source) {
        Set<String> modes = new LinkedHashSet<>();
        for (HistoryManager.CommandEntry entry : source) {
            if (entry.runMode != null && !entry.runMode.isEmpty()) {
                modes.add(entry.runMode);
            }
        }
        List<String> result = new ArrayList<>(modes);
        result.sort(String.CASE_INSENSITIVE_ORDER);
        return result;
    }

    /** Метка панели инструментов в едином стиле. */
    private static Label toolbarLabel(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("history-toolbar-label");
        return label;
    }

    /** Тонкий вертикальный разделитель групп панели инструментов. */
    private static Region verticalSeparator() {
        Region separator = new Region();
        separator.getStyleClass().add("history-toolbar-separator");
        return separator;
    }

    /** Модальное подтверждение действия. */
    private static boolean confirm(RunYBase owner, String title, String message) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.initOwner(owner.getMainStage());
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        return alert.showAndWait().filter(button -> button == ButtonType.OK).isPresent();
    }

    /**
     * Закрепляет команду или снимает закрепление.
     *
     * <p>Вызывается кликом по звёздочке, контекстным меню и Ctrl+D.
     * Команда, переданная в {@code entry}, может быть {@code null} — тогда
     * показывается предупреждение.
     */
    private static void toggleFavorite(RunYBase owner, ListView<HistoryManager.CommandEntry> listView,
                                       String platform, HistoryManager.CommandEntry entry, Runnable refresh) {
        if (entry == null) {
            owner.getNotificationService().showAlert(Alert.AlertType.WARNING, "Предупреждение", "Выберите команду!");
            return;
        }
        boolean newState = !entry.favorite;
        owner.getHistoryManager().setFavorite(platform, entry.command, newState);
        // Комментарий — главная информация об избранной команде, поэтому при добавлении
        // в избранное сразу предлагаем его задать
        if (newState) {
            String comment = FavoriteCommentDialog.show(owner, entry.command, entry.comment);
            if (comment != null) {
                owner.getHistoryManager().setFavoriteComment(platform, entry.command, comment);
            }
        }
        listView.getSelectionModel().select(entry);
        if (refresh != null) {
            refresh.run();
        } else {
            listView.refresh();
        }
    }

    /**
     * Открывает диалог редактирования комментария к выбранной команде.
     * Комментировать можно только избранные команды.
     */
    private static void editFavoriteComment(RunYBase owner, ListView<HistoryManager.CommandEntry> listView,
                                            String platform, Runnable refresh) {
        HistoryManager.CommandEntry selected = listView.getSelectionModel().getSelectedItem();
        if (selected == null) {
            owner.getNotificationService().showAlert(Alert.AlertType.WARNING, "Предупреждение", "Выберите команду!");
            return;
        }
        if (!selected.favorite) {
            owner.getNotificationService().showAlert(Alert.AlertType.INFORMATION, "Комментарий",
                    "Комментарий можно задать только для избранной команды.\n"
                            + "Сначала добавьте команду в избранное.");
            return;
        }
        String comment = FavoriteCommentDialog.show(owner, selected.command, selected.comment);
        if (comment == null) return;
        owner.getHistoryManager().setFavoriteComment(platform, selected.command, comment);
        if (refresh != null) {
            refresh.run();
        } else {
            listView.refresh();
        }
    }
}
