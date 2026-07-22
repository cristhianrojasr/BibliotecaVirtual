package com.biblioteca.view;

import java.util.Optional;

import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.layout.GridPane;

/**
 * Diálogo modal para cambiar la contraseña de un usuario existente.
 *
 * No es un controlador FXML: se construye programáticamente por ser un
 * formulario pequeño y autocontenido — evita crear un bean @Component
 * y un archivo .fxml adicionales solo para esto.
 */
public final class CambiarPasswordDialog {

    private static final int LONGITUD_MINIMA_PASSWORD = 8;

    private CambiarPasswordDialog() {
        // Clase utilitaria — no instanciar
    }

    /**
     * Muestra el diálogo modal para el username indicado.
     *
     * @return la nueva contraseña validada (coincide y tiene longitud mínima),
     *         o Optional.empty() si el usuario canceló.
     */
    public static Optional<String> mostrar(String username) {
        Dialog<String> dialog = new Dialog<>();
        dialog.setTitle("Cambiar contraseña");
        dialog.setHeaderText("Nueva contraseña para: " + username);

        ButtonType btnAceptarTipo = new ButtonType("Guardar", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(btnAceptarTipo, ButtonType.CANCEL);

        PasswordField pwdNueva = new PasswordField();
        pwdNueva.setPromptText("Nueva contraseña");
        pwdNueva.getStyleClass().add("campo-texto");

        PasswordField pwdConfirmar = new PasswordField();
        pwdConfirmar.setPromptText("Confirmar contraseña");
        pwdConfirmar.getStyleClass().add("campo-texto");

        Label lblError = new Label();
        lblError.getStyleClass().add("label-error");

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(20));
        grid.addRow(0, new Label("Nueva contraseña:"), pwdNueva);
        grid.addRow(1, new Label("Confirmar:"), pwdConfirmar);
        grid.add(lblError, 0, 2, 2, 1);

        DialogPane pane = dialog.getDialogPane();
        pane.setContent(grid);
        pane.getStylesheets().add(
                CambiarPasswordDialog.class.getResource("/css/estilos.css").toExternalForm());

        pane.lookupButton(btnAceptarTipo).setDisable(true);
        Runnable actualizarHabilitacion = () -> pane.lookupButton(btnAceptarTipo)
                .setDisable(pwdNueva.getText().isBlank() || pwdConfirmar.getText().isBlank());
        pwdNueva.textProperty().addListener((obs, old, nuevo) -> actualizarHabilitacion.run());
        pwdConfirmar.textProperty().addListener((obs, old, nuevo) -> actualizarHabilitacion.run());

        // Vetar el cierre del diálogo si la validación falla, mostrando el error sin cerrarlo
        pane.lookupButton(btnAceptarTipo).addEventFilter(ActionEvent.ACTION, event -> {
            String error = validar(pwdNueva.getText(), pwdConfirmar.getText());
            if (error != null) {
                lblError.setText(error);
                event.consume();
            }
        });

        dialog.setResultConverter(boton -> boton == btnAceptarTipo ? pwdNueva.getText() : null);

        return dialog.showAndWait();
    }

    private static String validar(String nueva, String confirmar) {
        if (nueva == null || nueva.length() < LONGITUD_MINIMA_PASSWORD) {
            return "La contraseña debe tener al menos " + LONGITUD_MINIMA_PASSWORD + " caracteres.";
        }
        if (!nueva.equals(confirmar)) {
            return "Las contraseñas no coinciden.";
        }
        return null;
    }
}
