package ba.fitnesspromjena.desktop.controller;

import ba.fitnesspromjena.core.model.ClientBlock;
import ba.fitnesspromjena.core.model.ClientSummary;
import ba.fitnesspromjena.core.model.UserStatus;
import ba.fitnesspromjena.core.service.AuthenticatedUser;
import ba.fitnesspromjena.core.service.ClientInvitation;
import ba.fitnesspromjena.core.service.ClientService;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import javafx.beans.InvalidationListener;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.Tooltip;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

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
                    name.maxWidthProperty().bind(list.widthProperty().subtract(104));
                    name.setTooltip(new Tooltip(item.fullName()));
                    var line = new HBox(10, initials(item), new VBox(4, name,
                            label(status(item.status()) + "  ·  #" + item.id(), "detail")));
                    line.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
                    setGraphic(line);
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

    void refresh() { refresh(0, ""); }

    private void refresh(long selectedId, String feedback) {
        add.setDisable(true);
        String term = query.getText().strip();
        list.getItems().clear();
        list.setPlaceholder(label("Učitavanje…", "muted"));
        count.setText("");
        hint("Učitavanje klijenata…");
        tasks.submit(() -> service.search(actor, term), rows -> {
            add.setDisable(false);
            list.getItems().setAll(rows);
            count.setText(feedback.isEmpty() ? "Broj klijenata: " + rows.size() : feedback);
            list.setPlaceholder(label(term.isEmpty() ? "Još nemate klijenata." : "Nema rezultata.", "muted"));
            hint(rows.isEmpty() ? (term.isEmpty() ? "Ovdje će se prikazati podaci odabranog klijenta."
                    : "Promijenite pretragu ili odaberite „Prikaži sve“.") : "Odaberite klijenta s liste.");
            rows.stream().filter(row -> row.id() == selectedId).findFirst().ifPresent(row -> {
                list.getSelectionModel().select(row);
                list.scrollTo(row);
            });
        }, () -> {
            add.setDisable(false);
            list.setPlaceholder(label("Lista nije dostupna.", "muted"));
            hint("Provjerite vezu s bazom i ponovite pretragu.");
        });
    }

    private void open(long id) {
        add.setDisable(false);
        hint("Učitavanje profila…");
        tasks.submit(() -> service.access(actor, id), result ->
                result.ifPresentOrElse(this::render, () -> hint("Profil nije dostupan. Osvježite listu.")),
                () -> hint("Profil nije učitan. Ponovite pretragu."));
    }

    private void hint(String message) {
        profile.getChildren().setAll(label("Profil klijenta", "heading"), label(message, "muted"));
    }

    private static Label initials(ClientSummary client) {
        var badge = new Label((client.firstName().substring(0, client.firstName().offsetByCodePoints(0, 1))
                + client.lastName().substring(0, client.lastName().offsetByCodePoints(0, 1)))
                .toUpperCase(java.util.Locale.ROOT));
        badge.getStyleClass().add("initials");
        badge.setMinSize(36, 36);
        badge.setPrefSize(36, 36);
        badge.setAlignment(javafx.geometry.Pos.CENTER);
        return badge;
    }

    private void render(ClientBlock.Overview access) {
        var data = access.profile();
        var client = data.client();
        var name = label(client.fullName(), "heading");
        name.setWrapText(true);
        var identity = new HBox(14, initials(client), new VBox(4,
                label("PROFIL KLIJENTA  /  #" + client.id(), "eyebrow"), name));
        identity.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        profile.getChildren().setAll(identity, label(status(client.status()),
                client.status() == UserStatus.BLOCKED ? "blocked-badge" : "badge"));
        field("E-mail adresa", data.email() == null ? "Još nije unesena" : data.email());
        field("Nalog kreiran", DATE.format(data.createdAt()));
        field("Upitnik", data.questionnaireCompletedAt() == null ? "Nije popunjen"
                : "Popunjen " + DATE.format(data.questionnaireCompletedAt()));
        var actions = new FlowPane(8, 8);
        actions.setPrefWrapLength(200);
        if (client.status() != UserStatus.PENDING) {
            profile.getChildren().addAll(label("Alati za klijenta", "field-title"), actions);
            var export = new Button("PDF izvještaj");
            export.setOnAction(e -> profile.getChildren().setAll(
                    new ReportPane(service, actor, client, tasks, () -> open(client.id()))));
            export.getStyleClass().add("secondary");
            actions.getChildren().add(export);
        }
        if (client.status() == UserStatus.ACTIVE) {
            var progress = new Button("Mjerenja i napredak");
            progress.setOnAction(e -> {
                var pane = new MeasurementPane(service, actor, client, tasks, () -> open(client.id()));
                profile.getChildren().setAll(pane);
                pane.load();
            });
            progress.getStyleClass().add("secondary");
            actions.getChildren().add(progress);
            var nutrition = new Button("Plan ishrane");
            nutrition.setOnAction(e -> {
                var pane = new NutritionPane(service.nutrition(), actor, client, tasks, () -> open(client.id()));
                profile.getChildren().setAll(pane);
                pane.load();
            });
            nutrition.getStyleClass().add("secondary");
            actions.getChildren().add(nutrition);
        }
        if (data.questionnaireCompletedAt() != null) {
            var show = new Button("Otvori upitnik");
            show.setOnAction(e -> questionnaire(client, ""));
            show.getStyleClass().add("secondary");
            actions.getChildren().add(show);
        }
        if (client.status() == UserStatus.PENDING) {
            var replace = new Button("Generiši novi kod");
            replace.setOnAction(e -> confirmReplacement(client, data.email()));
            profile.getChildren().add(replace);
            return;
        }
        profile.getChildren().add(new javafx.scene.control.Separator());
        var manage = new Button(client.status() == UserStatus.BLOCKED ? "Odblokiraj klijenta" : "Blokiraj klijenta");
        if (client.status() == UserStatus.BLOCKED) {
            if (access.history().isEmpty()) {
                profile.getChildren().add(label("Nedostaje zapis o blokadi. Provjerite migraciju V2.", "error"));
                return;
            }
            var current = access.history().getFirst();
            field("Blokada", current.until() == null ? "Do ručnog odblokiranja" : "Do " + local(current.until()));
            if (current.reason() != null) field("Interni razlog", current.reason());
            manage.setOnAction(e -> {
                if (confirm("Odblokirati klijenta?", client.fullName() + "\nPrekinuti treninzi ostaju prekinuti."))
                    change(client, () -> service.unblock(actor, client.id(), current.id()));
            });
        } else {
            manage.getStyleClass().add("block-client");
            manage.setOnAction(e -> form(access));
        }
        var reload = new Button("Osvježi");
        reload.getStyleClass().add("secondary");
        reload.setOnAction(e -> refresh(client.id(), ""));
        profile.getChildren().add(new FlowPane(8, 8, manage, reload));
        if (access.history().isEmpty()) return;
        profile.getChildren().add(label("Historija blokada", "field-title"));
        for (var entry : access.history()) {
            var end = entry.endedAt(access.asOf());
            String state = end == null ? "Aktivna" : (entry.released() == null ? "Istekla " : "Odblokiran ") + local(end);
            profile.getChildren().addAll(new Separator(),
                    label(entry.started() == null ? "Blokada prije V2" : local(entry.started()), "caption"),
                    label(state, "muted"),
                    label(entry.until() == null ? "Bez roka" : "Planirani istek: " + local(entry.until()), "detail"));
            if (entry.reason() != null) profile.getChildren().add(label(entry.reason(), "value"));
            if (entry.stopped() > 0) profile.getChildren().add(label("Prekinutih treninga: " + entry.stopped(), "detail"));
        }
    }

    private void questionnaire(ClientSummary client, String feedback) {
        hint("Učitavanje upitnika…");
        tasks.submit(() -> service.questionnaire(actor, client.id()), result -> {
            var back = new Button("Nazad na profil");
            back.setOnAction(e -> open(client.id()));
            profile.getChildren().setAll(back, label(client.fullName(), "heading"));
            if (!feedback.isEmpty()) profile.getChildren().add(label(feedback, "muted"));
            if (result.isEmpty()) {
                profile.getChildren().add(label("Upitnik nije dostupan.", "muted"));
                return;
            }
            var entry = result.get();
            var status = entry.status();
            var a = entry.answers();
            field("Posljednji upitnik", stamp(status.submittedAt()));
            field("Status", status.reviewedAt() == null ? "Čeka pregled" : "Pregledano " + stamp(status.reviewedAt()));
            field("Datum rođenja", DATE.format(a.birthDate()));
            field("Visina", a.heightCm() + " cm");
            if (a.weightKg() != null) field("Težina", a.weightKg() + " kg");
            field("Cilj", translate(a.goal()));
            if (a.goalOther() != null) field("Opis cilja", a.goalOther());
            field("Iskustvo", translate(a.experience()));
            field("Trening", a.daysPerWeek() + "× sedmično · " + (a.minutes() == 90 ? "90+" : a.minutes()) + " min");
            field("Poželjni dani", choices(a.days()));
            field("Mjesto", translate(a.location()));
            field("Oprema", choices(a.equipment()));
            if (a.equipmentOther() != null) field("Dodatna oprema", a.equipmentOther());
            if (a.allergies() != null) field("Alergije i hrana koju izbjegava", a.allergies());
            if (a.notes() != null) field("Napomena", a.notes());
            profile.getChildren().addAll(new Separator(), label("Zdravstveni upitnik", "heading"));
            if (a.warning()) profile.getChildren().add(label("Obratite pažnju na potvrdne odgovore.", "blocked-badge"));
            field("Srčano oboljenje", yes(a.heart()));
            field("Bol u prsima", yes(a.chest()));
            field("Vrtoglavica ili gubitak svijesti", yes(a.dizziness()));
            field("Problemi s kostima ili zglobovima", yes(a.joints()));
            field("Uzimanje lijekova", yes(a.medication()));
            field("Drugi razlog za ograničenje aktivnosti", yes(a.other()));
            if (a.limitations() != null) field("Ograničenja", a.limitations());
            field("Saglasnost zabilježena", stamp(entry.consentAt()));
            if (status.reviewedAt() == null) {
                var review = new Button("Označi kao pregledano");
                review.setOnAction(e -> {
                    review.setDisable(true);
                    tasks.submit(() -> service.reviewQuestionnaire(actor, client.id(), status.version()),
                            changed -> questionnaire(client, changed ? "Pregled je sačuvan." : "Upitnik je ažuriran. Provjerite status."),
                            () -> {
                                review.setDisable(false);
                                profile.getChildren().add(label("Pregled nije potvrđen. Pokušajte ponovo.", "muted"));
                            });
                });
                profile.getChildren().add(review);
            }
        }, () -> hint("Upitnik nije učitan. Osvježite listu."));
    }

    private static String stamp(Instant time) {
        return DateTimeFormatter.ofPattern("dd.MM.yyyy. HH:mm").format(time.atZone(ZoneId.systemDefault()));
    }

    private static String yes(boolean value) { return value ? "Da" : "Ne"; }

    private static String choices(java.util.List<String> values) {
        return values.isEmpty() ? "Nije navedeno" : String.join(", ", values.stream().map(ClientDirectory::translate).toList());
    }

    private static String translate(String value) {
        return switch (value) {
            case "FAT_LOSS" -> "Smanjenje masnog tkiva";
            case "MUSCLE_GAIN" -> "Mišićna masa";
            case "BODY_RECOMPOSITION" -> "Rekompozicija tijela";
            case "STRENGTH" -> "Snaga";
            case "CONDITIONING" -> "Kondicija";
            case "HEALTH_MOBILITY" -> "Zdravlje i mobilnost";
            case "MAINTENANCE" -> "Održavanje";
            case "OTHER" -> "Drugo";
            case "BEGINNER" -> "Početni nivo";
            case "INTERMEDIATE" -> "Srednji nivo";
            case "ADVANCED" -> "Napredni nivo";
            case "HOME" -> "Kod kuće";
            case "GYM" -> "Teretana";
            case "OUTDOOR" -> "Na otvorenom";
            case "MIXED" -> "Kombinovano";
            case "MON" -> "Pon";
            case "TUE" -> "Uto";
            case "WED" -> "Sri";
            case "THU" -> "Čet";
            case "FRI" -> "Pet";
            case "SAT" -> "Sub";
            case "SUN" -> "Ned";
            case "DUMBBELLS" -> "Bučice";
            case "BARBELL" -> "Šipka";
            case "BENCH" -> "Klupa";
            case "BANDS" -> "Trake";
            case "MACHINES" -> "Sprave";
            case "PULLUP" -> "Vratilo";
            default -> value;
        };
    }

    private static String local(java.time.LocalDateTime utc) {
        return InvitationForm.deadline(utc, ZoneId.systemDefault());
    }

    private boolean confirm(String title, String details) {
        var dialog = new Alert(Alert.AlertType.CONFIRMATION, details, ButtonType.YES, ButtonType.NO);
        TrainerTheme.style(dialog);
        dialog.initOwner(getScene().getWindow());
        dialog.setHeaderText(title);
        return dialog.showAndWait().orElse(ButtonType.NO) == ButtonType.YES;
    }

    private void form(ClientBlock.Overview access) {
        var client = access.profile().client();
        var zone = ZoneId.systemDefault();
        var temporary = new CheckBox("Privremena blokada");
        var day = new DatePicker(LocalDate.now(zone).plusDays(1));
        TrainerTheme.date(day);
        day.setEditable(false);
        day.setPrefWidth(150);
        var time = new TextField("00:00");
        time.setPrefColumnCount(5);
        var duration = new VBox(6, label("Istek · " + zone.getId() + " (HH:mm)", "muted"),
                new FlowPane(6, 6, day, time));
        duration.visibleProperty().bind(temporary.selectedProperty());
        duration.managedProperty().bind(temporary.selectedProperty());
        var reason = new TextArea();
        reason.setWrapText(true);
        reason.setPrefRowCount(2);
        reason.setPromptText("Opcionalno, do 255 znakova");
        var error = label("", "error");
        var back = new Button("Odustani");
        back.getStyleClass().add("secondary");
        back.setOnAction(e -> open(client.id()));
        var apply = new Button("Blokiraj");
        apply.getStyleClass().add("block-client");
        apply.setOnAction(e -> {
            try {
                String note = ClientBlock.normalize(reason.getText());
                Instant until = temporary.isSelected() ? WorkoutTime.parse(day.getValue(), time.getText(), zone) : null;
                if (until != null && !until.isAfter(Instant.now()))
                    throw new IllegalArgumentException("Istek blokade mora biti u budućnosti.");
                String deadline = until == null ? "Do ručnog odblokiranja" : "Do " + local(
                        java.time.LocalDateTime.ofInstant(until, java.time.ZoneOffset.UTC));
                String warning = access.running() == 0 ? "" :
                        "\nTreninga u toku: " + access.running() + ". Svi će biti trajno prekinuti.";
                if (confirm("Blokirati klijenta?", client.fullName() + " · #" + client.id() + "\n" + deadline + warning))
                    block(client, until, note, access.running() > 0);
            } catch (IllegalArgumentException invalid) {
                error.setText(invalid.getMessage());
            }
        });
        profile.getChildren().setAll(label("Blokiranje klijenta", "heading"), label(client.fullName(), "caption"),
                label("Pristup se ukida do ručnog odblokiranja ili do odabranog roka.", "muted"),
                temporary, duration, label("Interni razlog · vidi samo trener", "field-title"), reason,
                error, new FlowPane(8, 8, apply, back));
    }

    private void block(ClientSummary client, Instant until, String note, boolean stop) {
        change(client, () -> service.block(actor, client.id(), until, note, stop));
    }

    private void change(ClientSummary client, PageTasks.Work<ClientService.AccessResult> work) {
        if (isDisabled()) return;
        setDisable(true);
        tasks.submit(work, result -> {
            setDisable(false);
            String feedback = switch (result.outcome()) {
                case BLOCKED -> "Klijent je blokiran. Prekinuto treninga: " + result.stopped();
                case RELEASED -> "Klijent je odblokiran.";
                case UNAVAILABLE -> "Stanje je promijenjeno ili klijent nije dostupan.";
                case INVALID_DEADLINE -> "Rok nije važeći. Odaberite budući termin.";
                case CONFIRM_STOP -> "Trening je započet. Ponovite blokiranje i potvrdite prekid.";
            };
            refresh(client.id(), feedback);
        }, () -> {
            setDisable(false);
            refresh(client.id(), "Promjena nije potvrđena. Provjerite stanje prije ponavljanja.");
        });
    }

    private void newClient() {
        add.setDisable(true);
        tasks.cancelPending();
        list.getSelectionModel().clearSelection();
        var first = new TextField();
        var last = new TextField();
        var email = addressField(null);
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
            String mail = checkedAddress(email, error);
            if (mail != null) issue(given + " " + family, mail, () -> service.createClient(actor, given, family, mail));
        });
        first.setOnAction(e -> last.requestFocus());
        last.setOnAction(e -> email.requestFocus());
        email.setOnAction(e -> save.fire());
        profile.getChildren().setAll(label("Novi klijent", "heading"),
                label("Klijent pri aktivaciji potvrđuje ovu adresu i bira lozinku.", "muted"),
                label("Ime", "field-title"), first, label("Prezime", "field-title"), last,
                label("E-mail klijenta", "field-title"), email, error, new FlowPane(8, 8, save, cancel));
        first.requestFocus();
    }

    private TextField addressField(String current) {
        var email = new TextField(current == null ? "" : current);
        email.setPromptText("ime@primjer.ba");
        email.setAccessibleText("E-mail klijenta");
        return email;
    }

    private String checkedAddress(TextField email, Label error) {
        try {
            error.setText("");
            return ClientService.invitationEmail(email.getText());
        } catch (IllegalArgumentException invalid) {
            error.setText("Unesite ispravnu e-mail adresu klijenta.");
            email.requestFocus();
            return null;
        }
    }

    private void confirmReplacement(ClientSummary client, String current) {
        var email = addressField(current);
        var error = label("", "error");
        var confirm = new Button("Izradi novi kod");
        var cancel = new Button("Odustani");
        cancel.getStyleClass().add("secondary");
        cancel.setOnAction(e -> open(client.id()));
        confirm.setOnAction(e -> {
            String mail = checkedAddress(email, error);
            if (mail != null) issue(client.fullName(), mail, () -> service.reissue(actor, client.id(), mail));
        });
        email.setOnAction(e -> confirm.fire());
        profile.getChildren().setAll(label("Novi kod za aktivaciju", "heading"),
                label(client.fullName() + "  ·  #" + client.id(), "client-name"),
                label("Provjerite adresu. Oba prethodna koda prestaju važiti.", "muted"),
                label("E-mail klijenta", "field-title"), email, error,
                new FlowPane(8, 8, confirm, cancel));
    }

    private void issue(String name, String mail, PageTasks.Work<ClientInvitation> operation) {
        if (isDisabled()) return;
        setDisable(true);
        hint("Izdavanje koda…");
        tasks.submit(() -> {
            try {
                return operation.execute();
            } catch (ba.fitnesspromjena.core.exception.DuplicateEmailException taken) {
                return null;
            }
        }, invitation -> {
            setDisable(false);
            if (invitation == null) {
                hint("Adresa je zauzeta. Provjerite adresu ili pronađite postojećeg klijenta.");
                return;
            }
            query.clear();
            list.getItems().clear();
            list.setPlaceholder(label("Učitavanje…", "muted"));
            count.setText("");
            showInvitation(name, mail, invitation);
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

    private void showInvitation(String name, String mail, ClientInvitation invitation) {
        var code = new TextArea(invitation.code());
        code.setAccessibleText("Aktivacijski kod");
        code.setEditable(false);
        code.setWrapText(true);
        code.setPrefRowCount(1);
        code.setPrefColumnCount(12);
        code.setStyle("-fx-font-family: monospace; -fx-font-size: 24px; -fx-font-weight: bold;");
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
                label(mail, "muted"), label("Čeka aktivaciju", "badge"), code,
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
