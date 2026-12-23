package l1c;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.function.Consumer;

import javafx.beans.binding.Bindings;
import javafx.beans.binding.DoubleBinding;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Клетка ListView для отображения команды истории с временем последнего использования и режимом запуска.
 *
 * <p>Звёздочка в первой колонке — переключатель избранного: клик по ней закрепляет
 * команду или убирает из избранного, поэтому отдельной кнопки в панели диалога нет.
 */
public final class HistoryListCell extends ListCell<HistoryManager.CommandEntry> {
    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("dd.MM.yyyy в HH:mm");

    // Ширина фиксированных колонок: звезда 16 + описание/база 220 + режим 160 + время 110
    private static final double FIXED_COLUMNS_WIDTH = 16 + 220 + 160 + 110;
    // Пространство между 5 элементами: 4 * 10
    private static final double SPACING = 40;
    // Отступ контейнера 5 * 2 + отступ клетки ~6 * 2 + ширина полосы прокрутки ~14
    private static final double MARGIN_ALLOWANCE = 10 + 12 + 14;

    /** Ширина колонки со звёздочкой избранного, px */
    private static final double STAR_COLUMN_WIDTH = 16;

    /** Ширина первой колонки: описание избранной команды и имя базы, px */
    private static final double INFO_COLUMN_WIDTH = 220;

    /** Заливка строки избранной команды */
    private static final String FAVORITE_ROW_BG = "#FFF6DC";

    /** Цвет текста комментария избранной команды — главный текст строки */
    private static final String FAVORITE_COMMENT_FG = "#5A4300";

    /** Цвет контурной звёздочки у обычной (не закреплённой) команды */
    private static final String STAR_FG = "#B4B4B4";

    /** Подсказка вместо пустого комментария у избранной команды */
    private static final String NO_COMMENT_PLACEHOLDER = "Добавьте комментарий (F2) — по нему проще найти команду";

    /** Подсказка на звёздочке избранной команды */
    private static final String STAR_TOOLTIP_ON = "Открепить команду (Ctrl+D)";

    /** Подсказка на звёздочке обычной команды */
    private static final String STAR_TOOLTIP_OFF = "Закрепить команду — она всегда будет первой и не удалится из истории (Ctrl+D)";

    // @formatter:off
    private final HBox container      = new HBox(10);
    private final Label starLabel     = new Label();
    private final VBox  infoBox       = new VBox(2);
    private final Label commentLabel  = new Label();
    private final Label baseNameLabel = new Label();
    private final Label commandLabel  = new Label();
    private final VBox  commandBox    = new VBox(2);
    private final Label timeLabel     = new Label();
    private final Label modeLabel     = new Label();
    // @formatter oт

    private final SimpleDoubleProperty commandMaxWidth = new SimpleDoubleProperty(500);

    /** Действие по клику на звёздочку: закрепить/открепить команду строки */
    private final Consumer<HistoryManager.CommandEntry> favoriteToggle;

    private final Tooltip starTooltip = new Tooltip();

    public HistoryListCell(Consumer<HistoryManager.CommandEntry> favoriteToggle) {
        this.favoriteToggle = favoriteToggle;

        starLabel.setMinWidth(STAR_COLUMN_WIDTH);
        starLabel.setMaxWidth(STAR_COLUMN_WIDTH);
        starLabel.setAlignment(Pos.CENTER);
        // Звёздочка — переключатель избранного: курсор-рука и подсказка намёкают на кликабельность
        starLabel.setCursor(Cursor.HAND);
        starTooltip.setStyle(AppConstants.TOOLTIP_STYLE);
        starTooltip.setWrapText(true);
        Tooltip.install(starLabel, starTooltip);
        starLabel.setOnMouseClicked(e -> {
            HistoryManager.CommandEntry item = getItem();
            if (item != null && favoriteToggle != null) {
                // Событие гасим, иначе ListView обработает клик как выбор строки
                e.consume();
                favoriteToggle.accept(item);
            }
        });

        // Общая первая колонка: у избранной команды сверху описание (главная информация),
        // под ним имя базы; у обычной команды — только имя базы.
        commentLabel.setWrapText(true);
        baseNameLabel.setWrapText(true);
        infoBox.getChildren().addAll(commentLabel, baseNameLabel);
        infoBox.setMinWidth(INFO_COLUMN_WIDTH);
        infoBox.setMaxWidth(INFO_COLUMN_WIDTH);

        timeLabel.setMinWidth(110);
        timeLabel.setMaxWidth(110);

        modeLabel.setMinWidth(160);
        modeLabel.setMaxWidth(160);

        commandLabel.setWrapText(true);
        commandLabel.maxWidthProperty().bind(commandMaxWidth);
        commandBox.getChildren().add(commandLabel);
        HBox.setHgrow(commandBox, Priority.ALWAYS);

        container.getChildren().addAll(starLabel, infoBox, modeLabel, commandBox, timeLabel);
        container.setPadding(new Insets(5, 5, 5, 5));

        // Привязка ширины команды к ширине ListView — горизонтальной прокрутки нет
        listViewProperty().addListener((obs, oldLv, newLv) -> {
            if (oldLv != null) {
                commandMaxWidth.unbind();
            }
            if (newLv != null) {
                // Вычисляем доступную ширину: ширина ListView минус фиксированные колонки,
                // межэлементные отступы, отступы клетки и ScrollPane
                DoubleBinding available = Bindings.createDoubleBinding(() ->
                        Math.max(100, newLv.getWidth() - FIXED_COLUMNS_WIDTH - SPACING - MARGIN_ALLOWANCE),
                        newLv.widthProperty());
                commandMaxWidth.bind(available);
            }
        });
    }

    @Override
    protected void updateItem(HistoryManager.CommandEntry item, boolean empty) {
        super.updateItem(item, empty);
        if (empty || item == null) {
            setGraphic(null);
            return;
        }

        baseNameLabel.setText(extractBaseName(item.command));
        commandLabel.setText(item.command);
        modeLabel.setText(item.runMode != null && !item.runMode.isEmpty() ? item.runMode : "—");
        timeLabel.setText(item.lastUsed > 0 ? formatLastUsed(item.lastUsed) : "—");

        // Избранная команда помечается закрашенной звёздочкой, её строка выделяется фоном.
        // У обычной команды — контурная звёздочка: по ней видно, что строку можно закрепить
        boolean favorite = item.favorite;
        starLabel.setText(favorite ? "★" : "☆");
        starTooltip.setText(favorite ? STAR_TOOLTIP_ON : STAR_TOOLTIP_OFF);
        starLabel.setStyle("-fx-font-size: 12px; -fx-text-fill: "
                + (favorite ? AppConstants.COLOR_ACCENT : STAR_FG) + ";");

        // У избранной команды описание — главная информация: оно показывается первым,
        // крупным шрифтом, а имя базы — второй строкой. У обычной команды только имя базы.
        String comment = item.comment != null ? item.comment.trim() : "";
        boolean hasComment = favorite && !comment.isEmpty();
        commentLabel.setText(hasComment ? comment : NO_COMMENT_PLACEHOLDER);
        commentLabel.setVisible(favorite);
        commentLabel.setManaged(favorite);

        if (isSelected()) {
            container.setStyle("-fx-background-color: -fx-selection-bar;");
            baseNameLabel.setStyle(favorite
                    ? "-fx-font-size: 11px; -fx-text-fill: #E8E8E8; -fx-alignment: center-left;"
                    : "-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: white; -fx-alignment: center-left;");
            commandLabel.setStyle(favorite
                    ? "-fx-font-family: 'Consolas'; -fx-font-size: 11px; -fx-padding: 0; -fx-text-fill: #E8E8E8;"
                    : "-fx-font-family: 'Consolas'; -fx-font-size: 12px; -fx-padding: 2 0 2 0; -fx-text-fill: white;");
            commentLabel.setStyle(hasComment
                    ? "-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: white;"
                    : "-fx-font-size: 12px; -fx-font-style: italic; -fx-text-fill: #E8E8E8;");
            modeLabel.setStyle("-fx-font-size: 12px; -fx-text-fill: #E0E0E0; -fx-alignment: center-left;");
            timeLabel.setStyle("-fx-font-size: 12px; -fx-text-fill: #E0E0E0; -fx-alignment: center-right;");
            starLabel.setStyle("-fx-font-size: 12px; -fx-text-fill: white;");
        } else if (favorite) {
            container.setStyle("-fx-background-color: " + FAVORITE_ROW_BG + ";");
            baseNameLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #8A6A20; -fx-alignment: center-left;");
            commandLabel.setStyle("-fx-font-family: 'Consolas'; -fx-font-size: 11px; -fx-padding: 0; -fx-text-fill: #8A8A8A;");
            commentLabel.setStyle(hasComment
                    ? "-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: " + FAVORITE_COMMENT_FG + ";"
                    : "-fx-font-size: 12px; -fx-font-style: italic; -fx-text-fill: #A08A50;");
            modeLabel.setStyle("-fx-font-size: 12px; -fx-text-fill: #555555; -fx-alignment: center-left;");
            timeLabel.setStyle("-fx-font-size: 12px; -fx-text-fill: #555555; -fx-alignment: center-right;");
        } else {
            container.setStyle("-fx-background-color: transparent;");
            baseNameLabel.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #333333; -fx-alignment: center-left;");
            commandLabel.setStyle("-fx-font-family: 'Consolas'; -fx-font-size: 12px; -fx-padding: 2 0 2 0;");
            commentLabel.setStyle("-fx-font-size: 11px; -fx-font-style: italic; -fx-text-fill: gray;");
            modeLabel.setStyle("-fx-font-size: 12px; -fx-text-fill: #555555; -fx-alignment: center-left;");
            timeLabel.setStyle("-fx-font-size: 12px; -fx-text-fill: #555555; -fx-alignment: center-right;");
        }
        setGraphic(container);
    }

    /**
     * Извлекает имя базы из строки команды запуска 1С.
     * Для серверной базы (Srvr="...";Ref="...") возвращает Ref — имя базы на сервере.
     * Для файловой базы (File="...") возвращает путь к каталогу базы.
     * Для /IBName возвращает имя базы.
     */
    static String extractBaseName(String command) {
        if (command == null || command.isEmpty()) return "";

        // Ищем /IBConnectionString
        int idx = command.indexOf("/IBConnectionString");
        if (idx >= 0) {
            String rest = command.substring(idx + "/IBConnectionString".length()).trim();
            String connStr = extractQuotedValue(rest);
            if (connStr.isEmpty()) return "";
            return parseConnectionForBaseName(connStr);
        }

        // Ищем /IBName
        idx = command.indexOf("/IBName");
        if (idx >= 0) {
            String rest = command.substring(idx + "/IBName".length()).trim();
            return extractQuotedValue(rest);
        }

        return "";
    }

    /**
     * Извлекает значение из строки, начинающейся с кавычки (с поддержкой удвоенных кавычек).
     */
    private static String extractQuotedValue(String s) {
        if (s == null || s.isEmpty()) return "";
        if (s.charAt(0) != '"') {
            int space = s.indexOf(' ');
            return space > 0 ? s.substring(0, space) : s;
        }
        StringBuilder sb = new StringBuilder();
        int i = 1;
        while (i < s.length()) {
            if (s.charAt(i) == '"') {
                if (i + 1 < s.length() && s.charAt(i + 1) == '"') {
                    sb.append('"');
                    i += 2;
                } else {
                    break;
                }
            } else {
                sb.append(s.charAt(i));
                i++;
            }
        }
        return sb.toString();
    }

    /**
     * Парсит строку подключения и возвращает имя базы:
     * Ref="..." для серверной, File="..." для файловой.
     */
    private static String parseConnectionForBaseName(String connStr) {
        String ref = extractValueByKey(connStr, "Ref");
        if (ref != null && !ref.isEmpty()) return ref;

        String file = extractValueByKey(connStr, "File");
        if (file != null && !file.isEmpty()) return file;

        return "";
    }

    /**
     * Извлекает значение параметра key="value" из строки подключения.
     */
    private static String extractValueByKey(String connStr, String key) {
        String search = key + "=";
        int idx = connStr.indexOf(search);
        if (idx < 0) return null;
        String rest = connStr.substring(idx + search.length());
        if (rest.startsWith("\"")) {
            int end = rest.indexOf('"', 1);
            return end > 0 ? rest.substring(1, end) : null;
        }
        int end = rest.indexOf(';');
        return end > 0 ? rest.substring(0, end).trim() : rest.trim();
    }

    private String formatLastUsed(long timestamp) {
        long diff = System.currentTimeMillis() - timestamp;
        LocalDateTime dateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(timestamp), ZoneId.systemDefault());

        if (diff < 0) {
            return dateTime.format(DATE_TIME_FORMATTER);
        }
        if (diff < 60_000) {
            return "Только что";
        }
        if (diff < 3_600_000) {
            return diff / 60_000 + " мин. назад";
        }

        LocalDate nowDate = LocalDate.now();
        LocalDate eventDate = dateTime.toLocalDate();
        String time = String.format("%d:%02d", dateTime.getHour(), dateTime.getMinute());
        if (eventDate.equals(nowDate)) {
            return "Сегодня в " + time;
        }
        if (eventDate.equals(nowDate.minusDays(1))) {
            return "Вчера в " + time;
        }

        long daysDiff = ChronoUnit.DAYS.between(eventDate, nowDate);
        if (daysDiff >= 2 && daysDiff <= 6) {
            return daysDiff + " дн. назад, в " + time;
        }
        return dateTime.format(DATE_TIME_FORMATTER);
    }
}
