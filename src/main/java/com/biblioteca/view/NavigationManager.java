package com.biblioteca.view;

import java.util.Objects;
import java.util.function.Supplier;

import org.springframework.stereotype.Component;

import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;

/**
 * Gestiona el cambio de paneles en el área de contenido central del shell.
 *
 * SRP: única responsabilidad — reemplazar el Node en el StackPane de contenido.
 *      No sabe qué rol está activo ni qué contiene cada panel.
 *
 * OCP: acepta cualquier Node como panel — no necesita modificación cuando se
 *      agregan nuevas vistas en fases posteriores.
 *
 * Patrón Supplier<Node>: carga perezosa (lazy). El panel FXML se carga
 * solo cuando el usuario hace clic, no al arrancar la aplicación.
 */
@Component
public class NavigationManager {

    /** Área de contenido central. Se registra al mostrar cada shell. */
    private StackPane contentArea;

    /**
     * Registra el área de contenido donde se mostrarán los paneles.
     * Llamado desde {@code BAdministradorView.mostrar()} y {@code BPrestamistaView.mostrar()}
     * inmediatamente después de cargar el FXML del shell.
     */
    public void registrarContentArea(StackPane contentArea) {
        this.contentArea = Objects.requireNonNull(contentArea,
                "El área de contenido no puede ser null");
    }

    /**
     * Carga y muestra el panel retornado por el Supplier en el área de contenido.
     * Si ocurre un error al cargar el panel, muestra un Label descriptivo del error.
     *
     * @param panelSupplier proveedor del Node a mostrar (cargado de forma perezosa)
     */
    public void navegarA(Supplier<Node> panelSupplier) {
        Objects.requireNonNull(contentArea,
                "Debe llamarse registrarContentArea() antes de navegar.");
        try {
            Node panel = panelSupplier.get();
            contentArea.getChildren().setAll(panel);
        } catch (Exception e) {
            Label lblError = new Label("Error al cargar el panel: " + e.getMessage());
            lblError.setStyle("-fx-text-fill: #e74c3c; -fx-font-size: 14px;");
            contentArea.getChildren().setAll(lblError);
        }
    }
}
