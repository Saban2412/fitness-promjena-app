package ba.fitnesspromjena.desktop.controller;

import ba.fitnesspromjena.core.model.ClientSummary;
import ba.fitnesspromjena.core.model.ProgressReport;
import ba.fitnesspromjena.core.service.AuthenticatedUser;
import ba.fitnesspromjena.core.service.ClientService;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Locale;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

final class ReportPane extends VBox {
    private final LocalDate today = LocalDate.now(ProgressReport.ZONE);
    private final DatePicker from = picker(today.withDayOfMonth(1), "Od");
    private final DatePicker to = picker(today, "Do");
    private final Label message = new Label();

    ReportPane(ClientService service, AuthenticatedUser actor, ClientSummary client, PageTasks tasks, Runnable back) {
        super(12);
        var close = new Button("Nazad na profil");
        close.setOnAction(e -> back.run());
        var title = new Label("Izvještaj o napretku");
        title.getStyleClass().add("heading");
        title.setWrapText(true);
        var name = new Label(client.fullName());
        name.setWrapText(true);
        var month = new Button("Ovaj mjesec");
        var previous = new Button("Prošli mjesec");
        month.setOnAction(e -> dates(today.withDayOfMonth(1),today));
        previous.setOnAction(e -> dates(today.withDayOfMonth(1).minusMonths(1),today.withDayOfMonth(1).minusDays(1)));
        var info = new Label("Oba datuma su uključena. Treninzi se prikazuju prema zakazanom terminu u Sarajevu.");
        info.setWrapText(true);
        message.setWrapText(true);
        message.setMinHeight(USE_PREF_SIZE);
        var save = new Button("Izvezi PDF");
        getChildren().addAll(close,title,name,new FlowPane(8,8,month,previous),
                new Label("Od"),from,new Label("Do"),to,info,save,message);
        save.setOnAction(e -> {
            var start=from.getValue();
            var end=to.getValue();
            try { ProgressReport.validatePeriod(start,end); }
            catch (IllegalArgumentException invalid) {
                message.setText("Odaberite ispravan period. Početak mora biti prije kraja ili istog dana.");
                return;
            }
            var chooser=new FileChooser();
            chooser.setTitle("Sačuvaj izvještaj o napretku");
            chooser.setInitialFileName("FP-"+client.id()+"-"+start+"-"+end+".pdf");
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF dokument","*.pdf"));
            var selected=chooser.showSaveDialog(getScene().getWindow());
            if(selected==null) return;
            Path path=selected.getName().toLowerCase(Locale.ROOT).endsWith(".pdf")
                    ? selected.toPath() : selected.toPath().resolveSibling(selected.getName()+".pdf");
            setDisable(true);
            message.setText("Priprema izvještaja…");
            tasks.submit(() -> {
                var report=service.progressReport(actor,client.id(),start,end);
                if(report.isEmpty()) return "Profil više nije dostupan.";
                try {
                    write(path,report.get());
                    return (report.get().empty() ? "Za period nema podataka. " : "")+"PDF je sačuvan u "+path;
                } catch (FileAlreadyExistsException exists) {
                    return "Datoteka već postoji. Odaberite drugo ime.";
                } catch (IOException failure) {
                    return "PDF nije sačuvan. Provjerite odredište i dozvole za upis.";
                }
            }, result -> {setDisable(false);message.setText(result);},
                    () -> {setDisable(false);message.setText("Izvoz nije uspio. Provjerite vezu i pokušajte ponovo.");});
        });
    }

    static void write(Path target, ProgressReport report) throws IOException {
        byte[] bytes=ProgressPdf.render(report);
        Path tmp=Files.createTempFile(target.toAbsolutePath().getParent(),".fp-", ".tmp");
        try {
            Files.write(tmp,bytes);
            Files.move(tmp,target);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    private static DatePicker picker(LocalDate day,String name) {
        var picker=new DatePicker(day);
        picker.setAccessibleText(name);
        TrainerTheme.date(picker);
        picker.setEditable(false);
        return picker;
    }

    private void dates(LocalDate first,LocalDate last) {
        from.setValue(first);
        to.setValue(last);
        message.setText("");
    }
}
