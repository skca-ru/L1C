package l1c;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.function.Consumer;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import l1c.service.CommandParams;
import l1c.service.CommandParams.ParamChip;

/**
 * Карточка строки истории команд.
 *
 * <p>Вместо «простыни» текста строка показывает только то, что нужно для выбора:
 * <ul>
 *   <li>звезда избранного, иконка «заметка» и тонкая акцентная полоса слева,
 *       если у записи есть комментарий;</li>
 *   <li>крупно — имя базы, рядом — цветной бейдж режима запуска;</li>
 *   <li>комментарий пользователя акцентным цветом (полностью, до двух строк);</li>
 *   <li>компактные «чипы» значимых параметров ({@code /L ru}, {@code /AppArch x86}, …);</li>
 *   <li>справа — компактная дата последнего запуска.</li>
 * </ul>
 * Полная команда запуска не выводится в строке, а доступна в подсказке
 * (пароль {@code /P} в ней маскируется). Стили — в {@code app.css}, без инлайн-стилей.
 */
public final class HistoryListCell extends ListCell<HistoryManager.CommandEntry> {

    /** Формат даты для старых записей (компактный). */
    private static final DateTimeFormatter SHORT_DATE = DateTimeFormatter.ofPattern("dd.MM.yy");

    /** Ширина колонки со звёздочкой избранного, px. */
    private static final double STAR_COLUMN_WIDTH = 22;

    /** Ширина колонки с датой последнего запуска, px. */
    private static final double TIME_COLUMN_WIDTH = 112;

    /** Максимум чипов в строке; остальные сворачиваются в «+N». */
    private static final int MAX_CHIPS = 8;

    /** Порог, после которого комментарий обрезается (полный текст — в подсказке). */
    private static final int COMMENT_MAX_CHARS = 140;

    /** Подсказка на звёздочке избранной команды. */
    private static final String STAR_TOOLTIP_ON = "Открепить команду (Ctrl+D)";

    /** Подсказка на звёздочке обычной команды. */
    private static final String STAR_TOOLTIP_OFF = "Закрепить команду — она всегда будет первой и не удалится из истории (Ctrl+D)";

    /** Ширина колонки с иконкой «заметка», px. */
    private static final double NOTE_ICON_WIDTH = 16;

    /** Символ иконки «есть комментарий». */
    private static final String NOTE_ICON = "✎";

    // @formatter:off
    private final HBox     container      = new HBox(8);
    private final Label    starLabel      = new Label();
    private final Region   accentBar      = new Region();
    private final VBox     infoBox        = new VBox(3);
    private final HBox     headerRow      = new HBox(8);
    private final Label    noteIcon       = new Label();
    private final Label    baseNameLabel  = new Label();
    private final Label    modeBadge      = new Label();
    private final Label    commentLabel   = new Label();
    private final FlowPane chipsPane      = new FlowPane(4, 4);
    private final Label    timeLabel      = new Label();
    // @formatter:on

    /** Признак комментария у текущей записи: влияет на акцентную полосу. */
    private boolean hasCommentItem;

    /** Действие по клику на звёздочку: закрепить/открепить команду строки. */
    private final Consumer<HistoryManager.CommandEntry> favoriteToggle;

    private final Tooltip starTooltip    = new Tooltip();
    private final Tooltip commandTooltip = new Tooltip();
    private final Tooltip baseTooltip    = new Tooltip();
    private final Tooltip commentTooltip = new Tooltip();

    public HistoryListCell(Consumer<HistoryManager.CommandEntry> favoriteToggle) {
        this.favoriteToggle = favoriteToggle;

        // Акцентная полоса слева реагирует на выбор строки (без заливки строки)
        selectedProperty().addListener((obs, wasSelected, isNowSelected) -> updateAccentBar());

        // Звезда избранного — кликабельный переключатель
        starLabel.getStyleClass().add("history-star");
        starLabel.setMinWidth(STAR_COLUMN_WIDTH);
        starLabel.setMaxWidth(STAR_COLUMN_WIDTH);
        starLabel.setAlignment(Pos.CENTER);
        starLabel.setCursor(Cursor.HAND);
        installTooltip(starTooltip, starLabel);
        starLabel.setOnMouseClicked(e -> {
            HistoryManager.CommandEntry item = getItem();
            if (item != null && favoriteToggle != null) {
                // Событие гасим, иначе ListView обработает клик как выбор строки
                e.consume();
                favoriteToggle.accept(item);
            }
        });

        // Акцентная полоса слева — признак записи с комментарием
        accentBar.getStyleClass().add("history-accent-bar");
        accentBar.setMinWidth(3);
        accentBar.setPrefWidth(3);
        accentBar.setMaxWidth(3);
        accentBar.setMaxHeight(Double.MAX_VALUE);

        // Иконка «заметка»: фиксированная ширина, чтобы имя базы не смещалось
        // между строками с комментарием и без него
        noteIcon.getStyleClass().add("history-note-icon");
        noteIcon.setMinWidth(NOTE_ICON_WIDTH);
        noteIcon.setMaxWidth(NOTE_ICON_WIDTH);
        noteIcon.setAlignment(Pos.CENTER);

        // Верхняя строка карточки: иконка заметки + имя базы + бейдж режима
        baseNameLabel.getStyleClass().add("history-card-base");
        installTooltip(baseTooltip, baseNameLabel);
        modeBadge.getStyleClass().add("mode-badge");
        headerRow.setAlignment(Pos.CENTER_LEFT);
        headerRow.getChildren().addAll(noteIcon, baseNameLabel, modeBadge);

        // Комментарий — акцентный текст под именем базы
        commentLabel.getStyleClass().add("history-card-comment");
        commentLabel.setWrapText(true);
        installTooltip(commentTooltip, commentLabel);

        // Чипы параметров
        chipsPane.setAlignment(Pos.CENTER_LEFT);

        infoBox.getChildren().addAll(headerRow, commentLabel, chipsPane);
        HBox.setHgrow(infoBox, Priority.ALWAYS);

        timeLabel.getStyleClass().add("history-card-time");
        timeLabel.setMinWidth(TIME_COLUMN_WIDTH);
        timeLabel.setMaxWidth(TIME_COLUMN_WIDTH);
        timeLabel.setAlignment(Pos.CENTER_RIGHT);

        container.getStyleClass().add("history-card");
        container.setAlignment(Pos.CENTER_LEFT);
        container.setPadding(new Insets(9, 14, 9, 12));
        container.getChildren().addAll(starLabel, accentBar, infoBox, timeLabel);
        installTooltip(commandTooltip, container);
    }

    @Override
    protected void updateItem(HistoryManager.CommandEntry item, boolean empty) {
        super.updateItem(item, empty);
        if (empty || item == null) {
            hasCommentItem = false;
            updateAccentBar();
            setGraphic(null);
            setTooltip(null);
            return;
        }

        boolean favorite = item.favorite;
        String comment = item.comment != null ? item.comment.trim() : "";
        boolean hasComment = !comment.isEmpty();
        hasCommentItem = hasComment;

        // Иконка «заметка» — лёгкий индикатор наличия комментария
        noteIcon.setText(hasComment ? NOTE_ICON : "");

        // Звезда: закрашенная — избранное, контурная — обычная запись
        starLabel.setText(favorite ? "★" : "☆");
        starLabel.getStyleClass().removeAll("history-star-on", "history-star-off");
        starLabel.getStyleClass().add(favorite ? "history-star-on" : "history-star-off");
        starTooltip.setText(favorite ? STAR_TOOLTIP_ON : STAR_TOOLTIP_OFF);

        // Имя базы — главный крупный текст; полное имя уходит в подсказку
        String baseName = CommandParams.extractBaseName(item.command);
        if (baseName.isEmpty()) {
            baseName = CommandParams.maskPassword(item.command);
        }
        baseNameLabel.setText(baseName);
        baseTooltip.setText(baseName);

        // Бейдж режима с цветовой кодировкой
        String runMode = item.runMode != null && !item.runMode.isEmpty() ? item.runMode : AppConstants.MODE_NOT_SPECIFIED;
        modeBadge.setText(runMode);
        modeBadge.getStyleClass().removeAll("mode-badge-designer", "mode-badge-thin",
                "mode-badge-thick-managed", "mode-badge-thick-ordinary", "mode-badge-none");
        modeBadge.getStyleClass().add(modeCssClass(item.runMode));

        // Комментарий: акцентный текст, при переполнении — «…» и полный текст в подсказке
        commentLabel.setVisible(hasComment);
        commentLabel.setManaged(hasComment);
        if (hasComment) {
            String shown = comment.length() > COMMENT_MAX_CHARS
                    ? comment.substring(0, COMMENT_MAX_CHARS - 1) + "…"
                    : comment;
            commentLabel.setText(shown);
            commentTooltip.setText(comment);
        }

        // Чипы значимых параметров (длинные значения обрезаются с «…», полный текст — в подсказке)
        chipsPane.getChildren().clear();
        List<ParamChip> chips = CommandParams.extractChips(item.command);
        int shown = Math.min(chips.size(), MAX_CHIPS);
        for (int i = 0; i < shown; i++) {
            chipsPane.getChildren().add(UiFactory.createParamChip(chips.get(i)));
        }
        if (chips.size() > MAX_CHIPS) {
            Label more = new Label("+" + (chips.size() - MAX_CHIPS));
            more.getStyleClass().addAll("param-chip", "param-chip-more");
            chipsPane.getChildren().add(more);
        }

        // Тонкая акцентная полоса: выбранные строки и записи с комментарием (без заливки)
        updateAccentBar();

        timeLabel.setText(item.lastUsed > 0 ? formatLastUsed(item.lastUsed) : "—");

        // Полная команда — в подсказке, пароль маскируется
        commandTooltip.setText(CommandParams.maskPassword(item.command));

        setGraphic(container);
    }

    /**
     * Обновляет тонкую акцентную полоску слева: она видна у выбранной строки
     * ({@code #C8A046}) и у записей с комментарием ({@code #D9C48A}).
     * Полоска всегда занята в раскладке, поэтому контент строки не смещается.
     */
    private void updateAccentBar() {
        boolean selected = isSelected();
        boolean show = selected || hasCommentItem;
        accentBar.setVisible(show);
        accentBar.getStyleClass().removeAll("history-accent-bar-comment", "history-accent-bar-selected");
        if (selected) {
            accentBar.getStyleClass().add("history-accent-bar-selected");
        } else if (hasCommentItem) {
            accentBar.getStyleClass().add("history-accent-bar-comment");
        }
    }

    /** Подключает подсказку в стиле приложения к узлу. */
    private static void installTooltip(Tooltip tooltip, javafx.scene.Node node) {
        tooltip.setStyle(AppConstants.TOOLTIP_STYLE);
        tooltip.setWrapText(true);
        Tooltip.install(node, tooltip);
    }

    /** CSS-класс бейджа режима по названию режима запуска. */
    private static String modeCssClass(String runMode) {
        if (runMode == null || runMode.isEmpty()) {
            return "mode-badge-none";
        }
        String mode = runMode.toLowerCase();
        if (mode.contains("конфигуратор") || mode.contains("обновление")) {
            return "mode-badge-designer";
        }
        if (mode.contains("тонкий")) {
            return "mode-badge-thin";
        }
        // «Толстый клиент» различаем по управляемости: управляемое/обычное
        if (mode.contains("управляемое")) {
            return "mode-badge-thick-managed";
        }
        if (mode.contains("толстый")) {
            return "mode-badge-thick-ordinary";
        }
        return "mode-badge-none";
    }

    /** Компактная дата последнего запуска: «16:16», «вчера», «4 дн. назад». */
    private static String formatLastUsed(long timestamp) {
        long diff = System.currentTimeMillis() - timestamp;
        LocalDateTime dateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(timestamp), ZoneId.systemDefault());

        if (diff < 0) {
            return dateTime.format(SHORT_DATE);
        }
        if (diff < 60_000) {
            return "сейчас";
        }
        if (diff < 3_600_000) {
            return diff / 60_000 + " мин.";
        }

        LocalDate nowDate = LocalDate.now();
        LocalDate eventDate = dateTime.toLocalDate();
        String time = String.format("%d:%02d", dateTime.getHour(), dateTime.getMinute());
        if (eventDate.equals(nowDate)) {
            return time;
        }
        if (eventDate.equals(nowDate.minusDays(1))) {
            return "вчера";
        }
        long daysDiff = ChronoUnit.DAYS.between(eventDate, nowDate);
        if (daysDiff >= 2 && daysDiff <= 6) {
            return daysDiff + " дн. назад";
        }
        return dateTime.format(SHORT_DATE);
    }
}
