package l1c.ui;

import javafx.application.Platform;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.scene.control.Alert;

/**
 * Копирование текста в системный буфер обмена с подтверждением.
 * <p>
 * Вынесен из {@code RunYBase} (Этап 2 рефакторинга). Подтверждение
 * показывается через {@link NotificationService} относительно указанного
 * окна. Экземпляр создаётся {@code RunYBase} при старте и раздаётся через
 * геттер — состояние не глобальное.
 */
public final class ClipboardService {

    private final NotificationService notificationService;

    public ClipboardService(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    /**
     * Копирует текст в буфер обмена, показывает подтверждение
     * относительно окна по умолчанию.
     */
    public void copyToClipboard(String text) {
        copyToClipboard(text, null);
    }

    /**
     * Копирует текст в буфер обмена и показывает подтверждение
     * относительно указанного окна.
     *
     * @param owner окно-владелец уведомления (null — окно по умолчанию)
     */
    public void copyToClipboard(String text, Window owner) {
        if (text == null || text.isEmpty()) {
            return;
        }
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> copyToClipboard(text, owner));
            return;
        }
        try {
            ClipboardContent content = new ClipboardContent();
            content.putString(text);
            Clipboard.getSystemClipboard().setContent(content);
            notificationService.showAutoClosingAlert("Скопировано в буфер обмена", "Копирование", 2, owner);
        } catch (Exception e) {
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setTitle("Ошибка");
            alert.setHeaderText(null);
            alert.setContentText("Не удалось скопировать текст:\n" + e.getMessage());
            Window fallback = (owner instanceof Stage) ? owner : notificationService.getDefaultOwner();
            if (fallback instanceof Stage ownerStage) {
                alert.initOwner(ownerStage);
            }
            alert.showAndWait();
        }
    }
}