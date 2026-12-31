package ba.fitnesspromjena.desktop.controller;

import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

public final class TrainerController implements LoginFlow.View {
    @FXML private VBox loginPane;
    @FXML private javafx.scene.layout.StackPane shell;
    @FXML private javafx.scene.layout.HBox authPane;
    @FXML private TextField email;
    @FXML private PasswordField password;
    @FXML private TextField visiblePassword;
    @FXML private Button reveal;
    @FXML private Label message;

    @FXML private void initialize() {
        visiblePassword.textProperty().bindBidirectional(password.textProperty());
        reveal.disableProperty().bind(password.disableProperty());
        showPassword(false);
    }

    @FXML private void togglePassword() {
        showPassword(!visiblePassword.isVisible());
        TextField active = visiblePassword.isVisible() ? visiblePassword : password;
        active.requestFocus();
        active.end();
    }

    private void showPassword(boolean show) {
        visiblePassword.setManaged(show);
        visiblePassword.setVisible(show);
        password.setManaged(!show);
        password.setVisible(!show);
        reveal.setGraphic(TrainerTheme.icon(show ? TrainerTheme.Glyph.HIDE : TrainerTheme.Glyph.EYE));
        reveal.setAccessibleText(show ? "Sakrij lozinku" : "Prikaži lozinku");
    }
    @FXML private Button submitButton;
    @FXML private VBox adminPane;
    @FXML private VBox fields;
    @FXML private TextField firstName;
    @FXML private TextField lastName;
    @FXML private TextField trainerEmail;
    @FXML private PasswordField newPassword;
    @FXML private PasswordField confirmation;
    @FXML private Label feedback;
    @FXML private Button saveButton;
    @FXML private Button adminLogout;
    @FXML private Button backupButton;

    @FXML private void backup() {
        flow.backup();
    }

    private void backupBusy(boolean busy) {
        fields.setDisable(busy);
        adminLogout.setDisable(busy);
        backupButton.setDisable(busy);
        backupButton.setText(busy ? "Kopiram…" : "Backup baze");
    }

    @Override public void backingUp() {
        backupBusy(true);
    }

    @Override public void backupResult(String text, boolean success) {
        backupBusy(false);
        var dialog = new Alert(success ? Alert.AlertType.INFORMATION : Alert.AlertType.ERROR);
        TrainerTheme.style(dialog);
        dialog.initOwner(adminPane.getScene().getWindow());
        dialog.setTitle("Backup baze");
        dialog.setHeaderText(success ? "Kopija je sačuvana" : "Problem pri izradi kopije");
        var details = new TextArea(text);
        details.setEditable(false);
        details.setWrapText(true);
        details.setPrefRowCount(4);
        details.setPrefColumnCount(40);
        dialog.getDialogPane().setContent(details);
        dialog.showAndWait();
    }

    private LoginFlow flow;
    private java.util.function.Function<String, TrainerWorkspace> workspaceFactory;
    private TrainerWorkspace workspace;

    public void bind(LoginFlow flow, java.util.function.Function<String, TrainerWorkspace> workspaceFactory) {
        this.workspaceFactory = workspaceFactory;
        this.flow = flow;
        login("");
    }

    @FXML private void submit() {
        String secret = password.getText();
        password.clear();
        showPassword(false);
        flow.submit(email.getText(), secret);
    }

    @FXML private void logout() {
        flow.logout();
    }

    @Override public void login(String error) {
        hideAdmin();
        if (workspace != null) {
            workspace.close();
            shell.getChildren().remove(workspace);
            workspace = null;
        }
        authPane.setVisible(true);
        authPane.setManaged(true);
        loginPane.setManaged(true);
        loginPane.setVisible(true);
        password.clear();
        showPassword(false);
        if (error.isEmpty()) email.clear();
        message.setText(error);
        setBusy(false);
        if (email.getText().isBlank()) email.requestFocus();
        else password.requestFocus();
    }

    @Override public void pending() {
        message.setText("");
        setBusy(true);
    }

    private void setBusy(boolean busy) {
        email.setDisable(busy);
        password.setDisable(busy);
        submitButton.setDisable(busy);
        submitButton.setText(busy ? "Provjeravam podatke…" : "Prijavi se");
    }

    @Override public void home(String displayName) {
        hideAdmin();
        email.clear();
        password.clear();
        showPassword(false);
        loginPane.setVisible(false);
        loginPane.setManaged(false);
        authPane.setVisible(false);
        authPane.setManaged(false);
        workspace = workspaceFactory.apply(displayName);
        shell.getChildren().add(workspace);
    }

    @FXML private void saveTrainer() {
        String secret = newPassword.getText();
        String repeated = confirmation.getText();
        newPassword.clear();
        confirmation.clear();
        flow.createTrainer(firstName.getText(), lastName.getText(), trainerEmail.getText(), secret, repeated);
    }

    @Override public void admin() {
        login("");
        loginPane.setVisible(false);
        loginPane.setManaged(false);
        adminPane.setManaged(true);
        adminPane.setVisible(true);
        firstName.requestFocus();
    }

    private void hideAdmin() {
        adminPane.setVisible(false);
        adminPane.setManaged(false);
        result("", true);
    }

    @Override public void saving() {
        backupButton.setDisable(true);
        fields.setDisable(true);
        adminLogout.setDisable(true);
        saveButton.setText("Kreiram nalog…");
        feedback.setText("");
    }

    @Override public void result(String text, boolean success) {
        backupBusy(false);
        saveButton.setText("Kreiraj nalog");
        feedback.getStyleClass().removeAll("error", "success");
        feedback.getStyleClass().add(success ? "success" : "error");
        feedback.setText(text);
        newPassword.clear();
        confirmation.clear();
        if (success) {
            firstName.clear();
            lastName.clear();
            trainerEmail.clear();
        }
    }
}
