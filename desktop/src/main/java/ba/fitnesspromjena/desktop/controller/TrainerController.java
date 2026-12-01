package ba.fitnesspromjena.desktop.controller;

import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;

public final class TrainerController implements LoginFlow.View {
    @FXML private VBox loginPane;
    @FXML private VBox homePane;
    @FXML private TextField email;
    @FXML private PasswordField password;
    @FXML private Label message;
    @FXML private Label name;
    @FXML private Button submitButton;
    private LoginFlow flow;

    public void bind(LoginFlow flow) {
        this.flow = flow;
        login("");
    }

    @FXML private void submit() {
        String secret = password.getText();
        password.clear();
        flow.submit(email.getText(), secret);
    }

    @FXML private void logout() {
        flow.logout();
    }

    @Override public void login(String error) {
        name.setText("");
        homePane.setVisible(false);
        homePane.setManaged(false);
        loginPane.setManaged(true);
        loginPane.setVisible(true);
        password.clear();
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
        email.clear();
        password.clear();
        loginPane.setVisible(false);
        loginPane.setManaged(false);
        name.setText(displayName);
        homePane.setManaged(true);
        homePane.setVisible(true);
    }
}
