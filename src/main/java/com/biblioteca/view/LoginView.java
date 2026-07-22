package com.biblioteca.view;

import java.io.IOException;

import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

/**
 * Vista del login. Carga login.fxml y lo muestra en una nueva ventana.
 *
 * Patrón clave: FXMLLoader.setControllerFactory(ctx::getBean)
 * Permite que LoginFxController sea un bean Spring con inyección de dependencias,
 * en lugar de una clase instanciada manualmente por JavaFX.
 */
@Component
public class LoginView {

    private final ApplicationContext ctx;

    private Stage stage;

    public LoginView(ApplicationContext ctx) {
        this.ctx = ctx;
    }

    /**
     * Muestra la ventana de login. Si ya existe y está oculta, la vuelve a mostrar.
     * Si es la primera vez, la crea desde login.fxml.
     */
    public void mostrar() {
        try {
            if (stage == null) {
                stage = buildStage();
            }
            // Limpiar campos del controlador antes de mostrar
            LoginFxController controller = ctx.getBean(LoginFxController.class);
            controller.limpiarFormulario();

            stage.show();
            stage.toFront();
        } catch (IOException e) {
            throw new RuntimeException("No se pudo cargar login.fxml: " + e.getMessage(), e);
        }
    }

    private Stage buildStage() throws IOException {
        FXMLLoader loader = new FXMLLoader(
                getClass().getResource("/fxml/login.fxml"));
        // El controlador FXML es resuelto como bean Spring — permite inyección
        loader.setControllerFactory(ctx::getBean);
        Parent root = loader.load();

        Stage s = new Stage();
        s.setScene(new Scene(root));
        s.setTitle("Sistema Bibliotecario NUSEFA — Login");
        s.setResizable(false);
        return s;
    }
}
