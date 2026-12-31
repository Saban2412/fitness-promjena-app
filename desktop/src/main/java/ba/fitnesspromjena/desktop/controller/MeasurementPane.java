package ba.fitnesspromjena.desktop.controller;

import ba.fitnesspromjena.core.model.ClientSummary;
import ba.fitnesspromjena.core.model.Measurements.Input;
import ba.fitnesspromjena.core.model.Measurements.Metric;
import ba.fitnesspromjena.core.model.Measurements.Report;
import ba.fitnesspromjena.core.service.AuthenticatedUser;
import ba.fitnesspromjena.core.service.ClientService;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;

final class MeasurementPane extends VBox {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy.");
    private final ClientService service;
    private final AuthenticatedUser actor;
    private final ClientSummary client;
    private final PageTasks tasks;
    private final VBox content = new VBox(8);

    MeasurementPane(ClientService service, AuthenticatedUser actor, ClientSummary client, PageTasks tasks, Runnable back) {
        super(10);
        this.service = service;
        this.actor = actor;
        this.client = client;
        this.tasks = tasks;
        var close = new Button("Nazad na profil");
        close.setOnAction(e -> back.run());
        getChildren().addAll(close, text(client.fullName(), "heading"), text("MJERENJA I NAPREDAK","eyebrow"), content);
    }

    private static Label text(String value, String style) {
        var label = new Label(value);
        label.setWrapText(true);
        label.setMinHeight(USE_PREF_SIZE);
        label.getStyleClass().add(style);
        return label;
    }

    void load() {
        content.getChildren().setAll(text("Učitavanje…","muted"));
        tasks.submit(() -> service.measurements(actor,client.id()), data -> show(data,false),
                () -> content.getChildren().setAll(text("Mjerenja nisu dostupna. Osvježite profil.","muted")));
    }

    private static String number(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString().replace('.', ',');
    }

    private void show(Report report, boolean saved) {
        var add = new Button("Dodaj mjerenje");
        var refresh = new Button("Osvježi");
        refresh.setOnAction(e -> load());
        add.setOnAction(e -> edit(report));
        content.getChildren().setAll(new FlowPane(8,8,add,refresh));
        if (saved) content.getChildren().add(text("Mjerenje je sačuvano.","badge"));
        if (report.history().isEmpty()) {
            content.getChildren().add(text("Još nema mjerenja za ovog klijenta.","muted"));
            return;
        }
        for (var metric : report.metrics()) {
            if (metric.points().isEmpty()) continue;
            var current = metric.points().getFirst();
            String line = DATE.format(current.date());
            if (metric.change() != null) {
                var old = metric.points().get(1);
                line += "  ·  " + (metric.change().signum() > 0 ? "+" : "") + number(metric.change())
                        + " " + metric.unit() + " u odnosu na " + DATE.format(old.date())
                        + " (" + number(old.value()) + " " + metric.unit() + ")";
            } else line += "  ·  Prvo mjerenje";
            content.getChildren().addAll(text(metric.label() + "   " + number(current.value()) + " " + metric.unit(),"value"),
                    text(line,"detail"));
        }
        content.getChildren().addAll(new Separator(), text("HISTORIJA","eyebrow"));
        history(report,0);
    }

    private void history(Report report, int start) {
        int end = Math.min(start+10, report.history().size());
        for (var row : report.history().subList(start,end)) {
            var fields = new ArrayList<String>();
            for (var metric : Metric.values()) {
                var value = metric.read.apply(row.data());
                if (value != null) fields.add(metric.label+" "+number(value)+" "+metric.unit());
            }
            String source = switch (row.source()) {
                case "TRAINER" -> "Trener";
                case "CLIENT" -> "Klijent";
                default -> "Upitnik";
            };
            content.getChildren().addAll(text(DATE.format(row.data().date())+"  ·  "+source,"field-title"),
                    text(String.join("  ·  ", fields),"value"));
        }
        if (end < report.history().size()) {
            var next = new Button("Prikaži još");
            next.setOnAction(e -> { content.getChildren().remove(next); history(report,end); });
            content.getChildren().add(next);
        }
    }

    private static BigDecimal read(TextField field) {
        String value = field.getText().strip().replace(',', '.');
        if (value.isEmpty()) return null;
        if (!value.matches("[0-9]{1,3}([.][0-9]{1,2})?")) throw new IllegalArgumentException();
        return new BigDecimal(value);
    }

    private void edit(Report report) {
        var date = new DatePicker(report.today());
        TrainerTheme.date(date);
        date.setEditable(false);
        date.setAccessibleText("Datum mjerenja");
        content.getChildren().setAll(text("Datum mjerenja","field-title"),date,
                text("Unesite barem jednu mjeru. Težina 20–400 kg, obimi do 400 cm.","detail"));
        var fields = new ArrayList<TextField>();
        for (var metric : Metric.values()) {
            var field = new TextField();
            String name = metric.label+" ("+metric.unit()+")";
            field.setAccessibleText(name);
            field.setPromptText(metric == Metric.WEIGHT ? "npr. 82,50" : "npr. 85,5");
            fields.add(field);
            content.getChildren().addAll(text(name,"field-title"),field);
        }
        var error = text("","detail");
        var save = new Button("Sačuvaj mjerenje");
        var cancel = new Button("Odustani");
        cancel.setOnAction(e -> show(report,false));
        content.getChildren().addAll(error,new FlowPane(8,8,save,cancel));
        save.setOnAction(e -> {
            try {
                var input = new Input(date.getValue(), read(fields.get(0)), read(fields.get(1)), read(fields.get(2)),
                        read(fields.get(3)), read(fields.get(4)), read(fields.get(5)));
                input.validate(report.today());
                content.setDisable(true);
                tasks.submit(() -> service.recordMeasurement(actor,client.id(),input), data -> {
                    content.setDisable(false);
                    show(data,true);
                }, () -> {
                    content.setDisable(false);
                    error.setText("Unos nije potvrđen. Provjerite historiju prije ponovnog slanja.");
                });
            } catch (IllegalArgumentException invalid) {
                error.setText("Provjerite datum i vrijednosti. Težina ima do dvije decimale, obimi jednu.");
            }
        });
    }
}
