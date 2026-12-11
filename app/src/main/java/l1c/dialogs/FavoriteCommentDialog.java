package l1c.dialogs;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.VBox;
import l1c.AppConstants;
import l1c.RunYBase;

/**
 * Диалог редактирования комментария к избранной команде истории запусков.
 *
 * <p>Комментарий — короткое пояснение назначения команды, например:
 * «Запуск базы Платона с возможностью разработки схемы компоновки данных».
 */
public final class FavoriteCommentDialog {

    private FavoriteCommentDialog() {
    }

    /**
     * Показать диалог.
     *
     * @param owner         главное окно (владелец)
     * @param command       команда, к которой относится комментарий
     * @param currentComment текущий комментарий (может быть {@code null})
     * @return текст комментария; {@code null} — если диалог отменён
     */
    public static String show(RunYBase owner, String command, String currentComment) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Комментарий к избранной команде");
        dialog.setHeaderText("Опишите назначение команды (необязательно)");

        ButtonType okButtonType = new ButtonType("OK", ButtonBar.ButtonData.OK_DONE);
        ButtonType clearButtonType = new ButtonType("Очистить", ButtonBar.ButtonData.YES);
        ButtonType cancelButtonType = new ButtonType("Отмена", ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().addAll(okButtonType, clearButtonType, cancelButtonType);
        // OK по умолчанию — срабатывает от Enter
        if (dialog.getDialogPane().lookupButton(okButtonType) instanceof Button okBtn) {
            okBtn.setDefaultButton(true);
        }

        Label commandLabel = new Label(command != null && command.length() > 160
                ? command.substring(0, 157) + "..."
                : command);
        commandLabel.setWrapText(true);
        commandLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: gray;");

        TextArea commentArea = new TextArea(currentComment != null ? currentComment : "");
        commentArea.setPrefRowCount(4);
        commentArea.setPrefColumnCount(50);
        commentArea.setWrapText(true);
        commentArea.setPromptText("Например: \"Запуск базы Платона с возможностью разработки схемы компоновки данных\"");
        commentArea.setStyle("-fx-font-size: 12px; -fx-background-color: " +
                AppConstants.COLOR_INPUT_BG + "; -fx-border-color: " + AppConstants.COLOR_BUTTON_BORDER + "; -fx-border-width: 1px;");

        // Ctrl+Enter подтверждает ввод, Tab уводит фокус с TextArea на кнопку OK
        // (иначе Tab вставляет символ табуляции в текст комментария)
        commentArea.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ENTER && e.isControlDown()) {
                e.consume();
                dialog.setResult(okButtonType);
                dialog.close();
            } else if (e.getCode() == KeyCode.TAB) {
                e.consume();
                if (dialog.getDialogPane().lookupButton(okButtonType) instanceof Button okBtn) {
                    okBtn.requestFocus();
                }
            }
        });

        Label charCountLabel = new Label("0 / " + AppConstants.MAX_NOTE_LENGTH + " символов");
        charCountLabel.setStyle("-fx-font-size: 10px; -fx-text-fill: gray;");

        commentArea.textProperty().addListener((obs, old, newVal) -> {
            int len = newVal == null ? 0 : newVal.length();
            charCountLabel.setText(len + " / " + AppConstants.MAX_NOTE_LENGTH + " символов");
            charCountLabel.setStyle(len > AppConstants.MAX_NOTE_LENGTH ? "-fx-font-size: 10px; -fx-text-fill: red;"
                    : "-fx-font-size: 10px; -fx-text-fill: gray;");
        });

        VBox content = new VBox(8, commandLabel, commentArea, charCountLabel);
        content.setPadding(new Insets(10));
        dialog.getDialogPane().setContent(content);

        Platform.runLater(commentArea::requestFocus);

        return dialog.showAndWait()
                .filter(result -> result == okButtonType || result == clearButtonType)
                .map(result -> result == clearButtonType ? "" : commentArea.getText())
                .orElse(null);
    }
}