package l1c.ui;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.control.Alert;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;
import javafx.stage.Screen;
import javafx.stage.Window;
import javafx.util.Duration;
import l1c.AppConstants;

/**
 * Показ уведомлений пользователя: модальные {@link Alert} и немодальные
 * всплывающие уведомления с автозакрытием в правом нижнем углу окна.
 * <p>
 * Вынесен из {@code RunYBase} (Этап 2 рефакторинга). Экземпляр создаётся
 * {@code RunYBase} при старте и раздаётся через геттер: состояние (окно по
 * умолчанию, последний показанный popup) живёт в экземпляре, а не в статике,
 * поэтому сервис не связан с глобальным состоянием.
 */
public final class NotificationService {

    // Окно по умолчанию — главное окно приложения, задаётся при старте
    private Window defaultOwner;
    // Последнее показанное уведомление, чтобы закрывать его перед новым
    private Popup activePopup;

    /**
     * Задаёт окно по умолчанию, относительно которого позиционируются
     * уведомления без явного владельца. Вызывается из {@code RunYBase.start()}.
     */
    public void setDefaultOwner(Window owner) {
        defaultOwner = owner;
    }

    /** Возвращает окно по умолчанию (null, если ещё не задано). */
    public Window getDefaultOwner() {
        return defaultOwner;
    }

    /**
     * Показывает модальное окно. Безопасен для вызова из любого потока:
     * если вызов пришёл не из потока JavaFX, окно ставится в очередь Platform.runLater.
     */
    public void showAlert(Alert.AlertType type, String title, String message) {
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

    /**
     * Показывает короткое уведомление в правом нижнем углу окна по умолчанию.
     */
    public void showAutoClosingAlert(String message, String title, int delaySeconds) {
        showAutoClosingAlert(message, title, delaySeconds, null);
    }

    /**
     * Показывает короткое уведомление в правом нижнем углу указанного окна.
     * Popup вместо Alert: уведомление немодальное, не перехватывает фокус
     * и закрывается само по истечении delaySeconds (или по клику).
     * Нужно, когда действие выполнено из дочернего окна (например, копирование
     * из окна истории) — иначе уведомление появляется за активным окном
     * и пользователь не видит подтверждения.
     *
     * @param owner окно, относительно которого позиционируется уведомление;
     *              null — окно по умолчанию (главное окно приложения)
     */
    public void showAutoClosingAlert(String message, String title, int delaySeconds, Window owner) {
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> showAutoClosingAlert(message, title, delaySeconds, owner));
            return;
        }

        Window anchor = (owner != null) ? owner : defaultOwner;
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
            Rectangle2D vb = Screen.getPrimary().getVisualBounds();
            anchorRight = vb.getMaxX();
            anchorBottom = vb.getMaxY();
        }
        double x = anchorRight - content.getWidth() - 20;
        double y = anchorBottom - content.getHeight() - 20;
        popup.show(anchor, x, y);
        countdown.play();
    }
}