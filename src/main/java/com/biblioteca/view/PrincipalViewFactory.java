package com.biblioteca.view;

import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.biblioteca.model.Rol;

/**
 * Fábrica de vistas principales. Enruta a la ventana correcta según el rol del usuario.
 *
 * OCP — Open/Closed Principle:
 * El mapa de rutas es inmutable (Map.of). Agregar un nuevo rol (ej. DIRECTOR)
 * solo requiere crear su BDirectorView y agregar UNA entrada al mapa,
 * sin modificar este método ni la clase LoginController.
 *
 * DIP: las vistas son beans Spring inyectados por constructor.
 */
@Component
public class PrincipalViewFactory {

    private final BAdministradorView adminView;
    private final BPrestamistaView   prestamistaView;

    // Mapa inmutable: Rol → acción de navegación
    private final Map<Rol, Runnable> rutas;

    public PrincipalViewFactory(BAdministradorView adminView,
                                BPrestamistaView prestamistaView) {
        this.adminView       = adminView;
        this.prestamistaView = prestamistaView;
        // Method references — más limpias que lambdas para acciones sin parámetros
        this.rutas = Map.of(
            Rol.ADMINISTRADOR, adminView::mostrar,
            Rol.PRESTAMISTA,   prestamistaView::mostrar
        );
    }

    /**
     * Navega a la vista registrada para el rol dado.
     *
     * @throws IllegalStateException si el rol no tiene vista registrada
     */
    public void navegarSegunRol(Rol rol) {
        Optional.ofNullable(rutas.get(rol))
                .orElseThrow(() -> new IllegalStateException(
                        "No hay vista registrada para el rol: " + rol))
                .run();
    }
}
