package ba.fitnesspromjena.desktop.controller;

import ba.fitnesspromjena.core.model.ClientProfile;
import ba.fitnesspromjena.core.model.ClientSummary;
import ba.fitnesspromjena.core.model.UserStatus;
import ba.fitnesspromjena.core.service.AuthenticatedUser;
import ba.fitnesspromjena.core.service.ClientService;
import ba.fitnesspromjena.core.service.ClientInvitation;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import java.time.ZoneId;
import javafx.scene.layout.*;

import java.time.format.DateTimeFormatter;

final class ClientDirectory extends VBox {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy.");
    private final ClientService service;
    private final AuthenticatedUser actor;
    private final PageTasks tasks;
    private final TextField query = new TextField();
    private final ListView<ClientSummary> list = new ListView<>();
    private final VBox profile = new VBox(8);
    private final Label count = new Label();
    private final Button add = new Button("+ Novi klijent");

    ClientDirectory(ClientService service, AuthenticatedUser actor, PageTasks tasks) {
        super(14);
        this.service = service;
        this.actor = actor;
        this.tasks = tasks;
        query.setPromptText("Ime, prezime ili e-mail");
        query.setOnAction(e -> refresh());
        HBox.setHgrow(query, Priority.ALWAYS);
        var find = new Button("Pretraži");
        find.setOnAction(e -> refresh());
        var reset = new Button("Prikaži sve");
        reset.getStyleClass().add("secondary");
        reset.setOnAction(e -> { query.clear(); refresh(); });
        add.setOnAction(e -> newClient());
        query.setMinWidth(80);
        find.getStyleClass().add("secondary");
        list.setAccessibleText("Klijenti trenera");
        list.setPrefWidth(274);
        list.setMinWidth(210);
        list.setCellFactory(view -> new ListCell<>() {
            @Override protected void updateItem(ClientSummary item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(null);
                setText(null);
                if (!empty && item != null) {
                    var name = label(item.fullName(), "client-name");
                    name.setWrapText(false);
                    name.maxWidthProperty().bind(list.widthProperty().subtract(55));
                    name.setTooltip(new Tooltip(item.fullName()));
                    setGraphic(new VBox(4, name, label(status(item.status()) + "  ·  #" + item.id(), "detail")));
                }
            }
        });
        list.getSelectionModel().selectedItemProperty().addListener((obs, before, selected) -> {
            if (selected != null) {
                open(selected.id());
            }
            else {
                tasks.cancelPending();
                hint("Odaberite klijenta s liste.");
            }
        });
        profile.getStyleClass().add("card");
        var scroll = new ScrollPane(profile);
        profile.getChildren().addListener((javafx.beans.InvalidationListener) change -> scroll.setVvalue(0));
        scroll.setFitToWidth(true);
        scroll.setFitToHeight(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setMinWidth(220);
        scroll.setPrefWidth(340);
        scroll.getStyleClass().add("profile-scroll");
        HBox.setHgrow(scroll, Priority.ALWAYS);
        var body = new HBox(16, list, scroll);
        VBox.setVgrow(body, Priority.ALWAYS);
        count.getStyleClass().add("muted");
        getChildren().addAll(new HBox(10, query, find, reset, add), body, count);
    }

    void refresh() {
        add.setDisable(true);
        String term = query.getText().strip();
        list.getItems().clear();
        list.setPlaceholder(label("Učitavanje…", "muted"));
        count.setText("");
        hint("Učitavanje klijenata…");
        tasks.submit(() -> service.search(actor, term), rows -> {
            add.setDisable(false);
            list.getItems().setAll(rows);
            count.setText("Broj klijenata: " + rows.size());
            list.setPlaceholder(label(term.isEmpty() ? "Još nemate klijenata." : "Nema rezultata.", "muted"));
            hint(rows.isEmpty() ? (term.isEmpty() ? "Ovdje će se prikazati podaci odabranog klijenta."
                    : "Promijenite pretragu ili odaberite „Prikaži sve“.") : "Odaberite klijenta s liste.");
        }, () -> {
            add.setDisable(false);
            list.setPlaceholder(label("Lista nije dostupna.", "muted"));
            hint("Provjerite vezu s bazom i ponovite pretragu.");
        });
    }

    private void open(long id) {
        add.setDisable(false);
        hint("Učitavanje profila…");
        tasks.submit(() -> service.profile(actor, id), result ->
                result.ifPresentOrElse(this::render, () -> hint("Profil nije dostupan. Osvježite listu.")),
                () -> hint("Profil nije učitan. Ponovite pretragu."));
    }

    private void hint(String message) {
        profile.getChildren().setAll(label("Profil klijenta", "heading"), label(message, "muted"));
    }

    private void render(ClientProfile data) {
        var client = data.client();
        profile.getChildren().setAll(label("PROFIL KLIJENTA  /  #" + client.id(), "eyebrow"),
                label(client.fullName(), "heading"), label(status(client.status()), "badge"));
        field("E-mail adresa", data.email() == null ? "Još nije unesena" : data.email());
        field("Nalog kreiran", DATE.format(data.createdAt()));
        field("Upitnik", data.questionnaireCompletedAt() == null ? "Nije popunjen"
                : "Popunjen " + DATE.format(data.questionnaireCompletedAt()));
        if (client.status() == UserStatus.PENDING) {
            var replace = new Button("Generiši novi kod");
            replace.setOnAction(e -> confirmReplacement(client));
            profile.getChildren().add(replace);
        }
    }

    private void newClient() {
        add.setDisable(true);
        tasks.cancelPending();
        list.getSelectionModel().clearSelection();
        var first = new TextField();
        var last = new TextField();
        first.setPromptText("Ime klijenta");
        last.setPromptText("Prezime klijenta");
        var error = label("", "error");
        var save = new Button("Kreiraj klijenta");
        var cancel = new Button("Odustani");
        cancel.getStyleClass().add("secondary");
        cancel.setOnAction(e -> refresh());
        save.setOnAction(e -> {
            String given = first.getText().strip();
            String family = last.getText().strip();
            if (!InvitationForm.valid(given) || !InvitationForm.valid(family)) {
                error.setText("Unesite ime i prezime, svako do 100 znakova.");
                (InvitationForm.valid(given) ? last : first).requestFocus();
                return;
            }
            issue(given + " " + family, () -> service.createClient(actor, given, family));
        });
        first.setOnAction(e -> last.requestFocus());
        last.setOnAction(e -> save.fire());
        profile.getChildren().setAll(label("Novi klijent", "heading"),
                label("Klijent unosi e-mail i lozinku prilikom aktivacije.", "muted"),
                label("Ime", "field-title"), first, label("Prezime", "field-title"), last,
                error, new FlowPane(8, 8, save, cancel));
        first.requestFocus();
    }

    private void confirmReplacement(ClientSummary client) {
        var confirm = new Button("Izradi novi kod");
        var cancel = new Button("Odustani");
        cancel.getStyleClass().add("secondary");
        cancel.setOnAction(e -> open(client.id()));
        confirm.setOnAction(e -> issue(client.fullName(), () -> service.reissue(actor, client.id())));
        profile.getChildren().setAll(label("Novi kod za aktivaciju", "heading"),
                label(client.fullName() + "  ·  #" + client.id(), "client-name"),
                label("Prethodni kod prestaje važiti čim se izda novi. Želite li nastaviti?", "muted"),
                new FlowPane(8, 8, confirm, cancel));
    }

    private void issue(String name, PageTasks.Work<ClientInvitation> operation) {
        if (isDisabled()) return;
        setDisable(true);
        hint("Izdavanje koda…");
        tasks.submit(operation, invitation -> {
            setDisable(false);
            query.clear();
            list.getItems().clear();
            list.setPlaceholder(label("Učitavanje…", "muted"));
            count.setText("");
            showInvitation(name, invitation);
            add.setDisable(true);
            // A failed list refresh must never discard a successfully issued code.
            tasks.submit(() -> service.search(actor, ""), rows -> {
                add.setDisable(false);
                list.getItems().setAll(rows);
                count.setText("Broj klijenata: " + rows.size());
            }, () -> {
                add.setDisable(false);
                list.setPlaceholder(label("Lista nije učitana.", "muted"));
                count.setText("Nakon kopiranja koda osvježite listu.");
            });
        }, () -> {
            setDisable(false);
            add.setDisable(false);
            hint("Izdavanje koda nije potvrđeno. Provjerite listu prije ponovnog pokušaja.");
            var reload = new Button("Osvježi listu");
            reload.setOnAction(e -> { query.clear(); refresh(); });
            profile.getChildren().add(reload);
        });
    }

    private void showInvitation(String name, ClientInvitation invitation) {
        var code = new TextArea(invitation.code());
        code.setAccessibleText("Aktivacijski kod");
        code.setEditable(false);
        code.setWrapText(true);
        code.setPrefRowCount(2);
        code.setPrefColumnCount(12);
        code.setStyle("-fx-font-family: monospace;");
        var feedback = label("Kopirajte kod prije napuštanja prikaza. Pošaljite ga samo ovom klijentu.", "muted");
        var copy = new Button("Kopiraj kod");
        copy.setOnAction(e -> {
            var content = new ClipboardContent();
            content.putString(code.getText());
            try {
                if (Clipboard.getSystemClipboard().setContent(content)) {
                    feedback.setText("Kod je kopiran. Pošaljite ga samo ovom klijentu.");
                    return;
                }
            } catch (RuntimeException unavailable) {
                // The user can still select the visible code.
            }
            code.requestFocus();
            code.selectAll();
            feedback.setText("Automatsko kopiranje nije uspjelo. Pritisnite Ctrl+C.");
        });
        var done = new Button("Gotovo");
        done.getStyleClass().add("secondary");
        done.setOnAction(e -> {
            code.clear();
            refresh();
        });
        var zone = ZoneId.systemDefault();
        profile.getChildren().setAll(label("Aktivacijski kod", "heading"),
                label(name + "  ·  #" + invitation.clientId(), "client-name"),
                label("Čeka aktivaciju", "badge"), code,
                label("Vrijedi do " + InvitationForm.deadline(invitation.expiresAt(), zone)
                        + " (" + zone.getId() + ")", "muted"),
                feedback, new FlowPane(8, 8, copy, done));
    }

    void leave() {
        tasks.cancelPending();
        profile.getChildren().clear();
    }

    private void field(String caption, String value) {
        profile.getChildren().addAll(label(caption, "field-title"), label(value, "value"));
    }

    private static Label label(String text, String style) {
        var label = new Label(text);
        label.setWrapText(true);
        label.setMinHeight(USE_PREF_SIZE);
        label.getStyleClass().add(style);
        return label;
    }

    private static String status(UserStatus status) {
        return switch (status) {
            case ACTIVE -> "Aktivan";
            case PENDING -> "Čeka aktivaciju";
            case BLOCKED -> "Blokiran";
        };
    }
}
