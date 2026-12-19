package ba.fitnesspromjena.desktop.controller;

import ba.fitnesspromjena.core.model.TrainerNotification;
import ba.fitnesspromjena.core.service.AuthenticatedUser;
import ba.fitnesspromjena.core.service.NotificationService;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.LongConsumer;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

final class NotificationPane extends VBox {
    private final AuthenticatedUser actor;
    private final NotificationService service;
    private final PageTasks tasks;
    private final LongConsumer badge;
    private final LongConsumer openWorkout;
    private final Timeline timer;
    private final Label message = new Label();
    private final ListView<TrainerNotification> list = new ListView<>();
    private final Button mark = new Button("Označi kao pročitano");
    private final Button all = new Button("Označi sve kao pročitano");
    private final Button open = new Button("Otvori trening");
    private final DateTimeFormatter date = DateTimeFormatter.ofPattern("dd.MM.yyyy. HH:mm")
            .withZone(ZoneId.systemDefault());
    private boolean counting;

    NotificationPane(AuthenticatedUser actor, NotificationService service, PageTasks tasks,
                     LongConsumer badge, LongConsumer openWorkout) {
        super(12);
        this.actor = actor;
        this.service = service;
        this.tasks = tasks;
        this.badge = badge;
        this.openWorkout = openWorkout;
        var reload = new Button("Osvježi");
        reload.setOnAction(e -> refresh());
        all.getStyleClass().add("secondary");
        all.setOnAction(e -> acknowledge(list.getItems().stream().filter(TrainerNotification::unread)
                .map(TrainerNotification::id).toList(), null));
        mark.getStyleClass().add("secondary");
        mark.setOnAction(e -> {
            var item = selected();
            if (item != null && item.unread()) acknowledge(List.of(item.id()), null);
        });
        open.setOnAction(e -> {
            var item = selected();
            if (item == null || item.workoutId() == null) return;
            if (item.unread()) acknowledge(List.of(item.id()), item.workoutId());
            else openWorkout.accept(item.workoutId());
        });
        list.setAccessibleText("Obavijesti trenera");
        list.setPlaceholder(new Label("Još nema obavijesti."));
        list.setCellFactory(view -> new ListCell<TrainerNotification>() {
            @Override protected void updateItem(TrainerNotification item, boolean empty) {
                super.updateItem(item, empty);
                setText(null);
                setGraphic(null);
                if (empty || item == null) return;
                var state = new Label(item.unread() ? "Novo" : "Pročitano");
                state.getStyleClass().add(item.unread() ? "badge" : "detail");
                var when = new Label(date.format(item.createdAt()));
                when.getStyleClass().add("detail");
                var header = new HBox(12, state, when);
                header.setAlignment(Pos.CENTER_LEFT);
                var title = new Label(item.title());
                title.getStyleClass().add("caption");
                var body = new Label(item.body());
                for (var label : List.of(title, body)) {
                    label.setWrapText(true);
                    label.maxWidthProperty().bind(list.widthProperty().subtract(64));
                }
                setGraphic(new VBox(5, header, title, body));
            }
        });
        list.getSelectionModel().selectedItemProperty().addListener((o, before, after) -> buttons());
        VBox.setVgrow(list, Priority.ALWAYS);
        message.setWrapText(true);
        getChildren().addAll(new HBox(10, reload, all), message, list, new HBox(10, open, mark));
        buttons();
        timer = new Timeline(new KeyFrame(Duration.seconds(60), e -> count()));
        timer.setCycleCount(Timeline.INDEFINITE);
        timer.play();
        count();
    }

    private TrainerNotification selected() { return list.getSelectionModel().getSelectedItem(); }

    private void buttons() {
        var item = selected();
        open.setDisable(item == null || item.workoutId() == null);
        mark.setDisable(item == null || !item.unread());
        all.setDisable(list.getItems().stream().noneMatch(TrainerNotification::unread));
    }

    private void count() {
        if (isDisabled() || counting) return;
        counting = true;
        tasks.submit(() -> service.unread(actor), number -> {
            counting = false;
            badge.accept(number);
            if (getScene() != null && number != list.getItems().stream().filter(TrainerNotification::unread).count())
                refresh();
        }, () -> {
            counting = false;
            badge.accept(-1);
        });
    }

    void refresh() {
        if (!isDisabled()) acknowledge(List.of(), null);
    }

    private void acknowledge(List<Long> ids, Long target) {
        counting = false;
        setDisable(true);
        var previous = selected();
        message.setText("Učitavanje…");
        tasks.submit(() -> ids.isEmpty() ? service.list(actor) : service.markRead(actor, ids), rows -> {
            setDisable(false);
            list.getItems().setAll(rows);
            if (previous != null) rows.stream().filter(n -> n.id() == previous.id()).findFirst()
                    .ifPresent(n -> list.getSelectionModel().select(n));
            if (selected() == null && !rows.isEmpty()) list.getSelectionModel().selectFirst();
            long unread = rows.stream().filter(TrainerNotification::unread).count();
            badge.accept(unread);
            message.setText("Nepročitano: " + unread + "   ·   Ukupno: " + rows.size());
            buttons();
            if (target != null && getScene() != null) openWorkout.accept(target);
        }, () -> {
            setDisable(false);
            message.setText("Obavijesti nisu ažurirane. Kliknite Osvježi.");
            badge.accept(-1);
        });
    }

    void close() {
        timer.stop();
        tasks.close();
    }
}
