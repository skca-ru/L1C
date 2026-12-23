package l1c.dialogs;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextArea;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Modality;
import javafx.stage.Stage;
import l1c.AppConstants;
import l1c.UiFactory;
import l1c.HistoryListCell;
import l1c.HistoryManager;
import l1c.RunYBase;

/**
 * Полноценное окно истории команд для выбранной платформы.
 * Команды отображаются полностью, каждую можно скопировать,
 * двойной клик вставляет команду в TextArea и закрывает окно.
 */
public final class CommandHistoryDialog {

    private CommandHistoryDialog() {
    }

    public static void show(RunYBase owner, String platform, TextArea textArea) {
        Stage historyStage = new Stage();
        historyStage.initModality(Modality.APPLICATION_MODAL);
        historyStage.initOwner(owner.getMainStage());
        historyStage.setTitle("История команд — " + platform);
        historyStage.setResizable(true);

        // Заголовки колонок истории
        HBox headerRow = new HBox(10);
        headerRow.setPadding(new Insets(5, 5, 5, 5));
        headerRow.setStyle("-fx-background-color: " + AppConstants.COLOR_HIGHLIGHT_BG + "; -fx-font-weight: bold; -fx-font-size: 12px;");
        Label hdrStar = new Label("★");
        hdrStar.setMinWidth(16); hdrStar.setMaxWidth(16);
        hdrStar.setAlignment(Pos.CENTER);
        hdrStar.setTooltip(owner.createTooltip("Закреплённые команды: всегда первыми в списке и не удаляются автоматически"));
        Label hdrInfo = new Label("Описание / База");
        hdrInfo.setMinWidth(220); hdrInfo.setMaxWidth(220);
        hdrInfo.setTooltip(owner.createTooltip("У избранной команды описание — главная информация о том, что будет запущено; под ним имя базы"));
        Label hdrMode = new Label("Режим");
        hdrMode.setMinWidth(160); hdrMode.setMaxWidth(160);
        Label hdrCmd = new Label("Команда запуска");
        hdrCmd.setMaxWidth(500); HBox.setHgrow(hdrCmd, Priority.ALWAYS);
        Label hdrTime = new Label("Последний запуск");
        hdrTime.setMinWidth(110); hdrTime.setMaxWidth(110);
        headerRow.getChildren().addAll(hdrStar, hdrInfo, hdrMode, hdrCmd, hdrTime);

        // ListView для отображения команд. Звёздочка в строке — переключатель
        // закрепления, поэтому отдельной кнопки в панели нет
        ListView<HistoryManager.CommandEntry> historyListView = new ListView<>(owner.getHistoryManager().getCommandHistoryList(platform));
        historyListView.setCellFactory(lv -> new HistoryListCell(
                entry -> toggleFavorite(owner, historyListView, platform, entry)));
        historyListView.setPrefHeight(250);

        // Контекстное меню по правому клику — дублирует закрепление и комментарий
        // для тех, кто не догадался кликнуть по звёздочке
        MenuItem pinItem = new MenuItem("Закрепить команду");
        pinItem.setOnAction(e -> toggleFavorite(owner, historyListView, platform,
                historyListView.getSelectionModel().getSelectedItem()));
        MenuItem commentItem = new MenuItem("Комментарий…");
        commentItem.setOnAction(e -> editFavoriteComment(owner, historyListView, platform));
        ContextMenu contextMenu = new ContextMenu(pinItem, commentItem);
        contextMenu.setOnShowing(e -> {
            HistoryManager.CommandEntry selected = historyListView.getSelectionModel().getSelectedItem();
            boolean favorite = selected != null && selected.favorite;
            pinItem.setText(favorite ? "Открепить команду" : "Закрепить команду");
            pinItem.setDisable(selected == null);
            commentItem.setDisable(selected == null || !favorite);
        });
        historyListView.setContextMenu(contextMenu);

        // Кнопка редактирования комментария к избранной команде
        Button commentButton = UiFactory.createDialogButton("Комментарий…");
        commentButton.setTooltip(owner.createTooltip("Изменить комментарий к избранной команде (F2)"));
        commentButton.setOnAction(e -> editFavoriteComment(owner, historyListView, platform));

        // Кнопка копирования — второстепенная
        Button copyButton = UiFactory.createDialogButton("Копировать");
        copyButton.setTooltip(owner.createTooltip("Скопировать выбранную команду в буфер обмена"));
        copyButton.setOnAction(e -> {
            HistoryManager.CommandEntry selected = historyListView.getSelectionModel().getSelectedItem();
            if (selected != null && selected.command != null && !selected.command.isEmpty()) {
                owner.getClipboardService().copyToClipboard(selected.command, historyStage);
            } else {
                owner.getNotificationService().showAlert(Alert.AlertType.WARNING, "Предупреждение", "Выберите команду для копирования!");
            }
        });

        // Кнопка выбора (вставка в поле вывода) — подтверждающая, как OK в окне выбора базы
        Button selectButton = UiFactory.createDialogConfirmButton("В_ыбрать");
        selectButton.setTooltip(owner.createTooltip("Вставить выбранную команду в поле вывода и закрыть окно (Ctrl+Enter)"));
        selectButton.setOnAction(e -> {
            HistoryManager.CommandEntry selected = historyListView.getSelectionModel().getSelectedItem();
            if (selected != null && selected.command != null && !selected.command.isEmpty()) {
                textArea.setText(selected.command);
                historyStage.close();
            } else {
                owner.getNotificationService().showAlert(Alert.AlertType.WARNING, "Предупреждение", "Выберите команду!");
            }
        });

        // Кнопка закрытия — второстепенная, как Отмена в окне выбора базы
        Button closeButton = UiFactory.createDialogButton("Закрыть");
        closeButton.setOnAction(e -> historyStage.close());

        // Панель кнопок
        HBox buttonPanel = new HBox(10, commentButton, selectButton, copyButton, closeButton);
        buttonPanel.setAlignment(Pos.CENTER);
        buttonPanel.setPadding(new Insets(10, 0, 0, 0));

        // Основной контейнер
        VBox mainBox = new VBox(0, headerRow, historyListView);
        mainBox.setPadding(new Insets(0, 0, 0, 0));

        BorderPane pane = new BorderPane();
        pane.setCenter(mainBox);
        pane.setBottom(buttonPanel);
        pane.setPadding(new Insets(10));

        Scene scene = new Scene(pane, 1200, 400);
        scene.setFill(Color.TRANSPARENT);
        historyStage.setScene(scene);

        // Двойной клик вставляет команду и закрывает окно
        historyListView.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                HistoryManager.CommandEntry selected = historyListView.getSelectionModel().getSelectedItem();
                if (selected != null && selected.command != null && !selected.command.isEmpty()) {
                    textArea.setText(selected.command);
                    historyStage.close();
                }
            }
        });

        // Escape закрывает окно
        scene.addEventHandler(KeyEvent.ANY, e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                e.consume();
                historyStage.close();
            }
        });

        // Ctrl+Enter — нажать кнопку "Выбрать"
        scene.addEventHandler(KeyEvent.ANY, e -> {
            if (e.getCode() == KeyCode.ENTER && e.isControlDown()) {
                e.consume();
                selectButton.fire();
            }
        });

        // Ctrl+D — закрепить/открепить выбранную команду, F2 — комментарий
        scene.addEventHandler(KeyEvent.ANY, e -> {
            if (e.getCode() == KeyCode.D && e.isControlDown()) {
                e.consume();
                toggleFavorite(owner, historyListView, platform,
                        historyListView.getSelectionModel().getSelectedItem());
            } else if (e.getCode() == KeyCode.F2) {
                e.consume();
                commentButton.fire();
            }
        });


        historyListView.addEventHandler(KeyEvent.ANY, e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                e.consume();
                historyStage.close();
            }
        });
        pane.addEventHandler(KeyEvent.ANY, e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                e.consume();
                historyStage.close();
            }
        });

        historyStage.show();

        // Запрашиваем фокус на ListView после показа окна
        historyListView.setFocusTraversable(true);
        Platform.runLater(() -> historyListView.requestFocus());
    }

    /**
     * Закрепляет команду или снимает закрепление.
     *
     * <p>Вызывается кликом по звёздочке в строке, контекстным меню и Ctrl+D.
     * Команда, переданная в {@code entry}, может быть {@code null} — тогда
     * показывается предупреждение.
     */
    private static void toggleFavorite(RunYBase owner, ListView<HistoryManager.CommandEntry> listView,
                                       String platform, HistoryManager.CommandEntry entry) {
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
        listView.refresh();
    }

    /**
     * Открывает диалог редактирования комментария к выбранной команде.
     * Комментировать можно только избранные команды.
     */
    private static void editFavoriteComment(RunYBase owner, ListView<HistoryManager.CommandEntry> listView,
                                            String platform) {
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
        listView.refresh();
    }
}
