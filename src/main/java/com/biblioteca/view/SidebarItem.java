package com.biblioteca.view;

/**
 * Representa una entrada del menú lateral (sidebar).
 *
 * Record inmutable — Java 21. Las entradas del menú no deben mutar en runtime.
 * OCP: agregar una nueva opción al sidebar no modifica la lógica de renderización.
 *
 * @param etiqueta  Texto visible en el botón del sidebar
 * @param accion    Runnable ejecutado al hacer clic (method reference o lambda)
 */
public record SidebarItem(String etiqueta, Runnable accion) {}
