package ba.fitnesspromjena.desktop.controller;

import ba.fitnesspromjena.core.model.ClientSummary;
import ba.fitnesspromjena.core.model.NutritionPlan;
import ba.fitnesspromjena.core.service.AuthenticatedUser;
import ba.fitnesspromjena.core.service.NutritionService;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

final class NutritionPane extends VBox {
    private final NutritionService service;
    private final AuthenticatedUser actor;
    private final ClientSummary client;
    private final PageTasks tasks;
    private final VBox body = new VBox(10);
    private final Label info = label("", "detail");
    private NutritionPlan current;
    private Path selected;

    NutritionPane(NutritionService service, AuthenticatedUser actor, ClientSummary client, PageTasks tasks, Runnable back) {
        super(12);
        this.service = service;
        this.actor = actor;
        this.client = client;
        this.tasks = tasks;
        var close = new Button("Nazad na profil");
        close.setOnAction(e -> back.run());
        getChildren().addAll(close, label("Plan ishrane","heading"),label(client.fullName(),"value"),body,info);
    }

    private static Label label(String value, String style) {
        var text = new Label(value);
        text.setWrapText(true);
        text.setMinHeight(USE_PREF_SIZE);
        text.getStyleClass().add(style);
        return text;
    }

    void load() {
        body.getChildren().clear();
        info.setText("Učitavanje…");
        tasks.submit(() -> service.forTrainer(actor,client.id()), result -> {
            current = result.orElse(null);
            selected = null;
            render("");
        }, () -> info.setText("Plan nije dostupan. Osvježite profil klijenta."));
    }

    private void render(String message) {
        body.getChildren().setAll(label("TRENUTNI PLAN","eyebrow"));
        if (current == null) body.getChildren().add(label("Plan još nije dodijeljen.","muted"));
        else {
            var when = DateTimeFormatter.ofPattern("dd.MM.yyyy. HH:mm").withZone(ZoneId.systemDefault());
            body.getChildren().addAll(label(current.name(),"value"),
                    label(when.format(current.uploadedAt())+" · "+((current.sizeBytes()+1023)/1024)+" KB","detail"));
        }
        var pick = new Button("Odaberi PDF");
        pick.setOnAction(e -> {
            var dialog = new FileChooser();
            dialog.setTitle("Odaberi plan ishrane");
            dialog.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF dokument","*.pdf","*.PDF"));
            var file = dialog.showOpenDialog(getScene().getWindow());
            if (file != null) select(file.toPath());
        });
        body.getChildren().addAll(label("PDF do 10 MB i 100 stranica, bez lozinke.","detail"),pick);
        if (selected != null) {
            var upload = new Button(current==null ? "Dodijeli plan" : "Zamijeni plan");
            upload.setOnAction(e -> submit());
            body.getChildren().addAll(label("ODABRANI DOKUMENT","eyebrow"),label(selected.getFileName().toString(),"value"),
                    label(current==null ? "Provjerite da je odabran pravi klijent."
                            : "Nakon zamjene klijent može otvoriti samo novi plan.","detail"), upload);
        }
        info.setText(message);
    }

    void select(Path file) {
        selected = file;
        render("");
    }

    private record Result(NutritionPlan plan, String message) {}

    private void submit() {
        setDisable(true);
        info.setText("Provjera i spremanje dokumenta…");
        var path = selected;
        long version = current==null ? 0 : current.id();
        tasks.submit(() -> {
            try {
                return new Result(service.upload(actor,client.id(),path,version),"Plan je dodijeljen.");
            } catch (NutritionService.StalePlan conflict) {
                return new Result(null,"Plan se promijenio. Ponovo otvorite profil.");
            } catch (IllegalArgumentException invalid) {
                return new Result(null,"Odaberite ispravan, čitljiv PDF do 10 MB i 100 stranica, bez lozinke.");
            } catch (UncheckedIOException error) {
                return new Result(null,"Provjerite lokaciju za planove i dozvole za upis.");
            }
        }, result -> {
            setDisable(false);
            selected = null;
            if (result.plan()!=null) current = result.plan();
            render(result.message());
        }, () -> {
            setDisable(false);
            info.setText("Dodjela nije potvrđena. Osvježite profil i provjerite status klijenta.");
        });
    }
}
