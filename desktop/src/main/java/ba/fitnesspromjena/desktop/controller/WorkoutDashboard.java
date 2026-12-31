package ba.fitnesspromjena.desktop.controller;

import ba.fitnesspromjena.core.model.WorkoutAction;
import ba.fitnesspromjena.core.model.WorkoutOverview;
import ba.fitnesspromjena.core.model.WorkoutOverview.Details;
import ba.fitnesspromjena.core.model.WorkoutOverview.Movement;
import ba.fitnesspromjena.core.model.WorkoutOverview.SetEntry;
import ba.fitnesspromjena.core.model.WorkoutStatus;
import ba.fitnesspromjena.core.service.AuthenticatedUser;
import ba.fitnesspromjena.core.service.WorkoutOverviewService;
import ba.fitnesspromjena.core.service.WorkoutStatusService;
import ba.fitnesspromjena.desktop.controller.WorkoutFilter.View;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

final class WorkoutDashboard extends VBox {
    private record Person(long id, String name) {
        @Override public String toString() { return id == 0 ? name : name + "  ·  #" + id; }
    }
    private record Group(String label, View view, WorkoutStatus status) {
        @Override public String toString() { return label; }
    }
    private static final Person EVERYONE = new Person(0, "Svi klijenti");
    private static final Group ALL = new Group("Svi treninzi", View.ALL, null);
    private final AuthenticatedUser actor;
    private final WorkoutOverviewService service;
    private final WorkoutStatusService statuses;
    private final PageTasks tasks;
    private final ZoneId zone = ZoneId.systemDefault();
    private final DateTimeFormatter date = DateTimeFormatter.ofPattern("dd.MM.yyyy. HH:mm").withZone(zone);
    private final DateTimeFormatter clock = DateTimeFormatter.ofPattern("dd.MM.yyyy. HH:mm:ss").withZone(zone);
    private final ComboBox<Person> person = new ComboBox<>();
    private final ComboBox<Group> group = new ComboBox<>();
    private final DatePicker from = new DatePicker();
    private final DatePicker until = new DatePicker();
    private final ListView<WorkoutOverview> list = new ListView<>();
    private final VBox detail = new VBox(9);
    private final ScrollPane scroll = new ScrollPane(detail);
    private final Label counts = text("", "muted");
    private final Label notice = text("", "muted");
    private List<WorkoutOverview> rows = List.of();
    private boolean updating;

    WorkoutDashboard(AuthenticatedUser actor, WorkoutOverviewService service,
                     WorkoutStatusService statuses, PageTasks tasks) {
        super(10);
        this.actor = actor;
        this.service = service;
        this.statuses = statuses;
        this.tasks = tasks;
        getStyleClass().add("workout-dashboard");
        person.setAccessibleText("Klijent");
        person.getItems().add(EVERYONE);
        person.setValue(EVERYONE);
        group.setAccessibleText("Prikaz i status");
        group.getItems().addAll(ALL, new Group("Aktivni treninzi", View.ACTIVE, null),
                new Group("Historija", View.HISTORY, null));
        for (var status : WorkoutStatus.values()) group.getItems().add(new Group(title(status), View.ALL, status));
        group.setValue(ALL);
        for (var box : List.of(person, group)) {
            box.setMinWidth(120);
            box.setPrefWidth(180);
            box.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(box, Priority.ALWAYS);
            box.setOnAction(e -> filterChanged());
        }
        from.setAccessibleText("Termin od");
        until.setAccessibleText("Termin do");
        for (var picker : List.of(from, until)) {
            TrainerTheme.date(picker);
            picker.setEditable(false);
            picker.setPrefWidth(148);
            picker.setMinWidth(105);
            picker.valueProperty().addListener((o, a, b) -> filterChanged());
        }
        var reload = new Button("Osvježi");
        reload.setOnAction(e -> refresh());
        var reset = new Button("Poništi filtere");
        reset.getStyleClass().add("secondary");
        reset.setOnAction(e -> {
            updating = true;
            person.setValue(EVERYONE);
            group.setValue(ALL);
            from.setValue(null);
            until.setValue(null);
            updating = false;
            filterChanged();
        });
        var dates = new HBox(8, new Label("Od"), from, new Label("Do"), until, reset);
        dates.setAlignment(Pos.CENTER_LEFT);
        list.setAccessibleText("Treninzi prema terminu");
        list.setMinWidth(202);
        list.setPrefWidth(295);
        list.setCellFactory(view -> new ListCell<WorkoutOverview>() {
            @Override protected void updateItem(WorkoutOverview row, boolean empty) {
                super.updateItem(row, empty);
                setText(null);
                setGraphic(null);
                if (empty || row == null) return;
                var name = text(row.name(), "client-name");
                var client = text(row.clientName(), "detail");
                for (var label : List.of(name, client)) {
                    label.setWrapText(false);
                    label.setTooltip(new Tooltip(label.getText()));
                    label.maxWidthProperty().bind(list.widthProperty().subtract(56));
                }
                setGraphic(new VBox(4, text(date.format(row.scheduledAt()), "detail"), name, client, badge(row.status())));
            }
        });
        list.getSelectionModel().selectedItemProperty().addListener((o, old, selected) -> {
            if (updating) return;
            if (selected == null) {
                tasks.cancelPending();
                hint("Odaberite trening.");
            } else open(selected);
        });
        detail.getStyleClass().add("card");
        scroll.setFitToWidth(true);
        scroll.setMinWidth(228);
        scroll.setPrefWidth(345);
        scroll.getStyleClass().add("profile-scroll");
        HBox.setHgrow(scroll, Priority.ALWAYS);
        var body = new HBox(12, list, scroll);
        body.setMinHeight(120);
        VBox.setVgrow(body, Priority.ALWAYS);
        notice.managedProperty().bind(notice.visibleProperty());
        notice.setVisible(false);
        getChildren().addAll(new HBox(8, person, group, reload), dates, counts, body, notice);
    }

    private static String title(WorkoutStatus status) {
        return switch (status) {
            case ASSIGNED -> "Dodijeljen";
            case IN_PROGRESS -> "U toku";
            case COMPLETED -> "Završen";
            case STOPPED -> "Prekinut";
            case CANCELLED -> "Otkazan";
            case MISSED -> "Propušten";
            case SKIPPED -> "Preskočen";
        };
    }

    static Label badge(WorkoutStatus status) {
        var label = text(title(status), "workout-status");
        label.getStyleClass().add("status-" + status.name().toLowerCase(Locale.ROOT));
        return label;
    }

    private static Label text(String value, String style) {
        var label = new Label(value);
        label.setWrapText(true);
        label.setMinWidth(0);
        label.setMinHeight(USE_PREF_SIZE);
        label.getStyleClass().add(style);
        return label;
    }

    private void message(String value, boolean error) {
        notice.getStyleClass().removeAll("success", "error", "muted");
        notice.getStyleClass().add(error ? "error" : "success");
        notice.setText(value);
        notice.setVisible(!value.isBlank());
    }

    private void hint(String value) {
        detail.getChildren().setAll(text(value, "muted"));
        scroll.setVvalue(0);
    }

    void refresh() {
        if (!isDisabled()) reload("", false);
    }

    void showWorkout(long id) {
        updating = true;
        person.setValue(EVERYONE);
        group.setValue(ALL);
        from.setValue(null);
        until.setValue(null);
        updating = false;
        reload("", false, id);
    }

    private void reload(String feedback, boolean error) {
        reload(feedback, error, null);
    }

    private void reload(String feedback, boolean error, Long target) {
        setDisable(true);
        hint("Učitavanje treninga…");
        message("", false);
        var previous = person.getValue();
        tasks.submit(() -> service.list(actor), result -> {
            setDisable(false);
            rows = result;
            updating = true;
            var people = rows.stream().map(w -> new Person(w.clientId(), w.clientName()))
                    .distinct().sorted(Comparator.comparing(Person::name, String.CASE_INSENSITIVE_ORDER)
                            .thenComparingLong(Person::id)).toList();
            person.getItems().setAll(EVERYONE);
            person.getItems().addAll(people);
            person.setValue(people.stream().filter(p -> p.id() == previous.id()).findFirst().orElse(EVERYONE));
            updating = false;
            display(target);
            if (target != null && rows.stream().noneMatch(w -> w.id() == target))
                message("Trening iz obavijesti više nije dostupan.", true);
            else message(feedback, error);
        }, () -> {
            setDisable(false);
            rows = List.of();
            display();
            list.setPlaceholder(text("Lista nije dostupna.", "muted"));
            hint("Provjerite vezu i kliknite Osvježi.");
            message((feedback + " Osvježavanje nije uspjelo.").strip(), true);
        });
    }

    private void filterChanged() {
        if (updating || group.getValue() == null || person.getValue() == null) return;
        message("", false);
        display();
    }

    private void display() { display(null); }

    private void display(Long target) {
        tasks.cancelPending();
        var previous = list.getSelectionModel().getSelectedItem();
        var chosen = group.getValue();
        var filter = new WorkoutFilter(person.getValue().id(), chosen.view(), chosen.status(),
                from.getValue(), until.getValue());
        var visible = rows.stream().filter(w -> filter.matches(w, zone)).toList();
        long active = visible.stream().filter(WorkoutOverview::active).count();
        counts.setText("Prikazano: " + visible.size() + " od " + rows.size() + "     Aktivni: " + active
                + "     Historija: " + (visible.size() - active));
        updating = true;
        list.getSelectionModel().clearSelection();
        list.getItems().setAll(visible);
        updating = false;
        if (visible.isEmpty()) {
            String empty = !filter.valid() ? "Provjerite datume." : rows.isEmpty()
                    ? "Još nema treninga." : "Nema rezultata.";
            list.setPlaceholder(text(empty, "muted"));
            hint(!filter.valid() ? "Početni datum mora biti prije završnog ili isti dan."
                    : rows.isEmpty() ? "Prvi trening kreirajte u sekciji Dodjela treninga."
                    : "Promijenite kriterije ili poništite filtere.");
            return;
        }
        long preferred = target != null ? target : previous == null ? 0L : previous.id();
        var next = visible.stream().filter(w -> w.id() == preferred)
                .findFirst().orElse(target == null ? visible.getFirst() : null);
        if (next == null) {
            hint("Odaberite trening.");
            return;
        }
        list.getSelectionModel().select(next);
        list.scrollTo(next);
    }

    private void open(WorkoutOverview selected) {
        hint("Učitavanje detalja…");
        tasks.submit(() -> service.find(actor, selected.id()), result -> {
            if (result.isEmpty()) {
                hint("Trening više nije dostupan. Kliknite Osvježi.");
                return;
            }
            var data = result.get();
            if (!selected.equals(data.workout())) {
                rows = rows.stream().map(w -> w.id() == selected.id() ? data.workout() : w).toList();
                display();
                return;
            }
            render(data);
        }, () -> hint("Detalji nisu dostupni. Kliknite Osvježi."));
    }

    private void render(Details data) {
        var row = data.workout();
        var nodes = detail.getChildren();
        nodes.setAll(badge(row.status()), text(row.name(), "heading"),
                text(row.clientName() + "  ·  #" + row.clientId(), "caption"),
                text("Trening #" + row.id() + "  ·  " + zone.getId(), "detail"),
                text("Termin  " + date.format(row.scheduledAt()), "value"));
        if (data.startedAt() != null) nodes.add(text("Početak  " + clock.format(data.startedAt()), "muted"));
        if (data.finishedAt() != null) nodes.add(text((row.status() == WorkoutStatus.STOPPED ? "Prekid  " : "Kraj  ")
                + clock.format(data.finishedAt()), "muted"));
        if (data.stoppedByBlock()) nodes.add(text("Sistemski prekid zbog blokade naloga", "muted"));
        if (data.notes() != null && !data.notes().isBlank()) nodes.add(text(data.notes(), "value"));
        if (WorkoutAction.CANCEL.allows(row.status())) {
            var cancel = new Button("Otkaži trening");
            cancel.getStyleClass().add("cancel-workout");
            cancel.setOnAction(e -> cancel(row));
            nodes.add(cancel);
        }
        int total = data.exercises().stream().mapToInt(m -> m.sets().size()).sum();
        nodes.add(text("Vježbi: " + data.exercises().size() + "     Serija: " + total, "field-title"));
        for (var exercise : data.exercises()) {
            nodes.addAll(new Separator(), text(exercise.position() + ". " + exercise.name(), "caption"),
                    text("Odmor: " + exercise.restSeconds() + " s", "detail"));
            if (exercise.description() != null) nodes.add(text(exercise.description(), "muted"));
            if (exercise.videoUrl() != null) nodes.add(text(exercise.videoUrl(), "detail"));
            for (var set : exercise.sets()) {
                String kg = set.weightKg() == null ? "Bez tereta"
                        : set.weightKg().stripTrailingZeros().toPlainString().replace('.', ',') + " kg";
                nodes.add(text("#" + set.number() + "     " + set.reps() + " pon.     " + kg, "value"));
            }
        }
        scroll.setVvalue(0);
    }

    private void cancel(WorkoutOverview row) {
        var dialog = new Alert(Alert.AlertType.CONFIRMATION,
                row.clientName() + "  ·  " + date.format(row.scheduledAt()) + "\n" + row.name()
                        + "\nOtkazivanje je trajno. Trening ostaje u historiji.", ButtonType.YES, ButtonType.NO);
        TrainerTheme.style(dialog);
        dialog.initOwner(getScene().getWindow());
        dialog.setHeaderText("Otkazati trening #" + row.id() + "?");
        if (dialog.showAndWait().orElse(ButtonType.NO) != ButtonType.YES) return;
        setDisable(true);
        tasks.submit(() -> statuses.change(actor, row.id(), WorkoutAction.CANCEL), result -> {
            switch (result.outcome()) {
                case APPLIED -> reload("Trening #" + row.id() + " je otkazan.", false);
                case ALREADY_APPLIED -> reload("Trening #" + row.id() + " je već otkazan.", false);
                case INVALID_TRANSITION -> reload("Status se promijenio. Otkazivanje nije moguće.", true);
                case NOT_FOUND -> reload("Trening više nije dostupan.", true);
            }
        }, () -> reload("Otkazivanje nije potvrđeno. Provjerite status treninga #" + row.id() + ".", true));
    }
}
