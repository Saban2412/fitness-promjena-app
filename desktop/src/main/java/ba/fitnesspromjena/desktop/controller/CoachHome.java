package ba.fitnesspromjena.desktop.controller;

import ba.fitnesspromjena.core.service.AuthenticatedUser;
import ba.fitnesspromjena.core.service.ClientService;
import ba.fitnesspromjena.core.service.WorkoutOverviewService;
import ba.fitnesspromjena.desktop.controller.TrainerTheme.Glyph;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.function.LongConsumer;
import javafx.geometry.Pos;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

final class CoachHome extends ScrollPane {
    private final VBox body = new VBox(18);
    private final ZoneId zone = ZoneId.systemDefault();
    private final Button all;
    private final LongConsumer open;

    CoachHome(String name, Button workouts, Button dashboard, LongConsumer open) {
        this.open = open;
        this.all = dashboard;
        setFitToWidth(true);
        setHbarPolicy(ScrollBarPolicy.NEVER);
        getStyleClass().add("profile-scroll");
        setContent(body);
        body.setFillWidth(true);
        var greeting = label("Pozdrav, " + name.strip().split("\\s+")[0] + "!", "welcome");
        greeting.setTooltip(new Tooltip(name));
        var intro = new VBox(10, greeting);
        intro.setAlignment(Pos.CENTER_LEFT);
        if (workouts != null) {
            var add = new Button("Dodijeli trening", TrainerTheme.icon(Glyph.ARROW));
            add.setContentDisplay(javafx.scene.control.ContentDisplay.RIGHT);
            add.setOnAction(e -> workouts.fire());
            intro.getChildren().add(add);
        }
        var art = plates();
        var hero = new StackPane(art, intro);
        StackPane.setAlignment(art, Pos.CENTER_RIGHT);
        StackPane.setAlignment(intro, Pos.CENTER_LEFT);
        hero.getStyleClass().add("hero");
        hero.setMinWidth(0);
        intro.setMinWidth(0);
        art.visibleProperty().bind(hero.widthProperty().greaterThan(535));
        art.managedProperty().bind(art.visibleProperty());
        intro.maxWidthProperty().bind(hero.widthProperty().subtract(
                javafx.beans.binding.Bindings.when(art.visibleProperty()).then(295).otherwise(50)));
        body.getChildren().add(hero);
    }

    void refresh(PageTasks tasks, AuthenticatedUser actor, ClientService clients, WorkoutOverviewService overview) {
        var loading = label("Učitavanje rasporeda…", "muted");
        body.getChildren().setAll(body.getChildren().getFirst(), loading);
        tasks.submit(() -> TrainingWeek.of(LocalDate.now(zone), zone, clients.search(actor, ""), overview.list(actor)),
                this::show, () -> loading.setText("Pregled nije dostupan. Pokušajte ponovo pomoću dugmeta za osvježavanje."));
    }

    void show(TrainingWeek week) {
        var metrics = new HBox(14,
                metric("Aktivni klijenti", week.activeClients(), Glyph.PEOPLE, "green"),
                metric("Treninzi danas", week.agenda().size(), Glyph.CALENDAR, "blue"),
                metric("Završeni ove sedmice", week.completed(), Glyph.CHECK, "purple"));
        var more = new Button("Svi treninzi", TrainerTheme.icon(Glyph.ARROW));
        more.setContentDisplay(javafx.scene.control.ContentDisplay.RIGHT);
        more.getStyleClass().add("quiet");
        more.setOnAction(e -> all.fire());
        var heading = new HBox(6, label("Današnji raspored", "heading"), gap(), more);
        heading.setAlignment(Pos.CENTER_LEFT);
        var agenda = card(heading);
        if (week.agenda().isEmpty()) {
            var blank = label("Danas nema zakazanih treninga.", "muted");
            blank.setWrapText(true);
            agenda.getChildren().add(blank);
        }
        var time = DateTimeFormatter.ofPattern("HH:mm").withZone(zone);
        for (var row : week.agenda()) {
            var names = new VBox(4, label(row.name(), "client-name"), label(row.clientName(), "detail"));
            names.setMinWidth(0);
            names.setPrefWidth(0);
            HBox.setHgrow(names, Priority.ALWAYS);
            var line = new HBox(14, label(time.format(row.scheduledAt()), "time"), names, WorkoutDashboard.badge(row.status()));
            line.setAlignment(Pos.CENTER_LEFT);
            var button = new Button("", line);
            button.setContentDisplay(javafx.scene.control.ContentDisplay.GRAPHIC_ONLY);
            button.setMaxWidth(Double.MAX_VALUE);
            button.setMinWidth(0);
            line.prefWidthProperty().bind(button.widthProperty().subtract(14));
            button.getStyleClass().add("agenda-row");
            String info = time.format(row.scheduledAt()) + " · " + row.name() + " · " + row.clientName();
            button.setTooltip(new Tooltip(info));
            button.setAccessibleText(info);
            button.setOnAction(e -> open.accept(row.id()));
            agenda.getChildren().add(button);
        }
        var chart = chart(week);
        var lower = new javafx.scene.layout.GridPane();
        lower.setHgap(14);
        lower.setVgap(14);
        var left = new javafx.scene.layout.ColumnConstraints();
        var right = new javafx.scene.layout.ColumnConstraints();
        left.setHgrow(Priority.ALWAYS);
        right.setHgrow(Priority.ALWAYS);
        lower.getColumnConstraints().addAll(left, right);
        lower.add(agenda, 0, 0);
        lower.add(chart, 1, 0);
        javafx.scene.layout.GridPane.setValignment(chart, javafx.geometry.VPos.TOP);
        chart.setMaxHeight(Region.USE_PREF_SIZE);
        Runnable arrange = () -> {
            boolean stacked = lower.getWidth() < 790;
            left.setPercentWidth(stacked ? 100 : 58);
            right.setPercentWidth(stacked ? 0 : 42);
            javafx.scene.layout.GridPane.setColumnIndex(chart, stacked ? 0 : 1);
            javafx.scene.layout.GridPane.setRowIndex(chart, stacked ? 1 : 0);
        };
        lower.widthProperty().addListener((o, a, b) -> arrange.run());
        arrange.run();
        body.getChildren().setAll(body.getChildren().getFirst(), metrics, lower);
    }

    private static VBox chart(TrainingWeek week) {
        var graph = card(label("Treninzi po danima", "heading"));
        var start = week.today().with(java.time.DayOfWeek.MONDAY);
        var day = DateTimeFormatter.ofPattern("dd.MM.");
        graph.getChildren().add(label(day.format(start) + " – " + day.format(start.plusDays(6)), "detail"));
        var bars = new HBox(5);
        bars.setAlignment(Pos.BOTTOM_CENTER);
        var max = week.daily().stream().mapToInt(i -> i).max().orElse(0);
        String[] names = {"Pon", "Uto", "Sri", "Čet", "Pet", "Sub", "Ned"};
        for (int i = 0; i < names.length; i++) {
            var count = week.daily().get(i);
            var bar = new Region();
            bar.getStyleClass().add("bar");
            bar.setMaxWidth(26);
            bar.setPrefHeight(count == 0 ? 2 : 98.0 * count / max);
            var name = label(names[i], "detail");
            if (week.today().equals(start.plusDays(i))) {
                name.getStyleClass().add("lime");
                bar.getStyleClass().add("today-bar");
            }
            var col = new VBox(8, label(count.toString(), "caption"), bar, name);
            col.setAlignment(Pos.BOTTOM_CENTER);
            col.setPrefWidth(0);
            col.setMinWidth(0);
            HBox.setHgrow(col, Priority.ALWAYS);
            bars.getChildren().add(col);
        }
        bars.setPrefHeight(156);
        graph.getChildren().add(bars);
        return graph;
    }

    private static VBox card(javafx.scene.Node header) {
        var box = new VBox(9, header);
        box.setMinWidth(0);
        box.getStyleClass().add("card");
        return box;
    }

    private static HBox metric(String title, long count, Glyph glyph, String color) {
        var round = new StackPane(TrainerTheme.icon(glyph));
        round.getStyleClass().addAll("metric-icon", color);
        round.setMinSize(40, 40);
        round.setMaxSize(40, 40);
        var caption = label(title, "detail");
        caption.setWrapText(true);
        var info = new VBox(1, caption, label(Long.toString(count), "score"));
        info.setMinWidth(0);
        var box = new HBox(14, round, info);
        box.setMinWidth(0);
        box.setPrefWidth(0);
        box.setAlignment(Pos.CENTER_LEFT);
        box.getStyleClass().addAll("card", "stat");
        HBox.setHgrow(box, Priority.ALWAYS);
        round.visibleProperty().bind(box.widthProperty().greaterThan(205));
        round.managedProperty().bind(round.visibleProperty());
        return box;
    }

    private static Label label(String s, String style) {
        var label = new Label(s);
        label.getStyleClass().add(style);
        label.setMinWidth(0);
        return label;
    }

    private static Region gap() {
        var space = new Region();
        HBox.setHgrow(space, Priority.ALWAYS);
        return space;
    }

    private static Canvas plates() {
        var canvas = new Canvas(280, 148);
        var g = canvas.getGraphicsContext2D();
        g.translate(142, 73);
        g.rotate(-18);
        g.scale(.89, .89);
        for (int y = -60; y <= 60; y += 10) {
            g.setStroke(Color.web("#b9ff39", .14));
            g.strokeLine(-130 + Math.abs(y), y, 130 - Math.abs(y), y);
        }
        g.setFill(Color.web("#bac5ad"));
        g.fillRoundRect(-88, -8, 176, 16, 4, 4);
        g.setStroke(Color.web("#424b3b"));
        for (int i = -44; i < 45; i += 5) g.strokeLine(i, -7, i + 4, 7);
        for (int side : new int[]{-1, 1}) {
            g.save();
            g.scale(side, 1);
            for (int i = 0; i < 4; i++) {
                int x = 55 + 16 * i, r = new int[]{54,46,34,15}[i];
                g.setFill(Color.web("#171b14"));
                g.setStroke(Color.web("#a6df43"));
                g.setLineWidth(1.5);
                g.fillOval(x - 20, -r, 40, r * 2);
                g.strokeOval(x - 20, -r, 40, r * 2);
                g.fillRect(x, -r, 12, r * 2);
                g.strokeLine(x, -r, x+12, -r);
                g.strokeLine(x, r, x+12, r);
                g.setFill(Color.web(i == 1 ? "#b9ff39" : "#364328"));
                g.fillOval(x - 8, -r, 40, r * 2);
                g.strokeOval(x - 8, -r, 40, r * 2);
            }
            g.restore();
        }
        return canvas;
    }
}
