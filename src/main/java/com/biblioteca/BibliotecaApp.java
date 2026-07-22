package com.biblioteca;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import com.biblioteca.config.AppConfig;
import com.biblioteca.view.LoginView;

import javafx.application.Application;
import javafx.stage.Stage;

/**
 * Punto de entrada principal del Sistema Bibliotecario NUSEFA.
 *
 * Extiende javafx.application.Application para integrar JavaFX con Spring:
 * 1. main() inicia el contexto Spring (beans, BD, HikariCP)
 * 2. launch() inicia el toolkit de JavaFX y llama start()
 * 3. start() pide el LoginView al contexto Spring y lo muestra
 * 4. stop() cierra limpiamente el contexto Spring al salir
 */
public class BibliotecaApp extends Application {

    private static final Logger log = LoggerFactory.getLogger(BibliotecaApp.class);

    // El contexto Spring se comparte entre main() y start() a través del campo estático
    private static AnnotationConfigApplicationContext ctx;

    public static void main(String[] args) {
        log.info("=== Iniciando Sistema Bibliotecario NUSEFA ===");
        try {
            ctx = new AnnotationConfigApplicationContext(AppConfig.class);
            log.info("Spring context iniciado — {} beans registrados", ctx.getBeanDefinitionCount());
            // launch() bloquea hasta que la aplicación JavaFX se cierra
            launch(args);
        } catch (Exception e) {
            log.error("Error fatal al iniciar la aplicacion: {}", e.getMessage(), e);
            System.exit(1);
        }
    }

    /**
     * Llamado por JavaFX en el Application Thread una vez que el toolkit está listo.
     * Obtiene LoginView del contexto Spring y muestra la ventana de login.
     */
    @Override
    public void start(Stage primaryStage) {
        // El primaryStage no se usa directamente — cada View crea su propio Stage
        // Fase 3 puede refactorizar esto para reutilizar el primaryStage en el shell
        primaryStage.hide();
        ctx.getBean(LoginView.class).mostrar();
    }

    /**
     * Llamado por JavaFX al cerrar la última ventana o al llamar Platform.exit().
     * Cierra el contexto Spring limpiamente (HikariCP, transacciones pendientes).
     */
    @Override
    public void stop() {
        log.info("=== Cerrando Sistema Bibliotecario NUSEFA ===");
        if (ctx != null) {
            ctx.close();
        }
    }
}
