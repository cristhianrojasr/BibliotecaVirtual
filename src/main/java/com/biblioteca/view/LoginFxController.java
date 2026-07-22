package com.biblioteca.view;

import java.net.URL;
import java.util.ResourceBundle;

import org.springframework.stereotype.Component;

import com.biblioteca.controller.LoginController;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;

/**
 * Controlador FXML de la vista de login.
 *
 * Es un bean Spring (@Component) para que FXMLLoader lo resuelva vía
 * ctx::getBean (setControllerFactory). Esto permite la inyección de
 * LoginController por constructor.
 *
 * SRP: solo conecta los controles FXML con LoginController.
 * No tiene lógica de autenticación — esa vive en AutenticacionService.
 */
@Component
public class LoginFxController implements Initializable {

    @FXML private TextField     txtUsername;
    @FXML private PasswordField txtPassword;
    @FXML private Label         lblError;
    @FXML private Button        btnLogin;

    private final LoginController loginController;

    public LoginFxController(LoginController loginController) {
        this.loginController = loginController;
    }

    @Override
    public void initialize(URL url, ResourceBundle resourceBundle) {
        // Limpiar error al escribir en cualquier campo
        txtUsername.textProperty().addListener((obs, old, val) -> lblError.setText(""));
        txtPassword.textProperty().addListener((obs, old, val) -> lblError.setText(""));
    }

    /**
     * Acción del botón "Ingresar" (también se dispara con Enter por defaultButton=true).
     *
     * loginController.login() retorna:
     *   Optional.empty()       → login exitoso, la ventana se oculta (la vista destino ya está visible)
     *   Optional.of(mensaje)   → error, mostrar mensaje en la UI
     */
    @FXML
    public void onLogin(ActionEvent event) {
        String username = txtUsername.getText().strip();
        String password = txtPassword.getText();

        if (username.isBlank() || password.isBlank()) {
            lblError.setText("Ingrese usuario y contraseña.");
            return;
        }

        // Deshabilitar botón durante el proceso para evitar doble click
        btnLogin.setDisable(true);

        loginController.login(username, password).ifPresentOrElse(
            error -> {
                lblError.setText(error);
                btnLogin.setDisable(false);
                txtPassword.clear();
                Platform.runLater(txtPassword::requestFocus);
            },
            () -> {
                // Login exitoso — la vista del rol ya fue mostrada por PrincipalViewFactory
                btnLogin.setDisable(false);
                ocultarVentana();
            }
        );
    }

    /** Limpia el formulario. Llamado por LoginView antes de mostrar la ventana. */
    public void limpiarFormulario() {
        txtUsername.clear();
        txtPassword.clear();
        lblError.setText("");
        btnLogin.setDisable(false);
        Platform.runLater(txtUsername::requestFocus);
    }

    private void ocultarVentana() {
        btnLogin.getScene().getWindow().hide();
    }
}
