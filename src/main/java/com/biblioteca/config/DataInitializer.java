package com.biblioteca.config;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.biblioteca.util.PasswordHasher;

/**
 * Inicializador de datos del sistema.
 *
 * Se ejecuta una sola vez al arrancar el contexto Spring.
 * Crea los usuarios y roles iniciales si no existen,
 * usando BCrypt para hashear las contraseñas por defecto.
 *
 * Contraseñas por defecto (deben cambiarse en producción):
 *   admin        → admin123
 *   prestamista  → prestamista123
 */
@Component
public class DataInitializer {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final JdbcTemplate jdbc;

    public DataInitializer(DataSource dataSource) {
        this.jdbc = new JdbcTemplate(dataSource);
    }

    @EventListener(ContextRefreshedEvent.class)
    public void inicializar() {
        asegurarUsuarioAdmin();
        asegurarUsuarioPrestamista();
    }

    private void asegurarUsuarioAdmin() {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM usuario WHERE username = 'admin'", Integer.class);
        if (count == null || count == 0) {
            String hash = PasswordHasher.hashear("admin123");
            jdbc.update(
                    "INSERT INTO usuario (nombre, apellido, username, password_hash, tipo_usuario) " +
                    "VALUES (?, ?, ?, ?, ?)",
                    "Administrador", "Sistema", "admin", hash, "ADMINISTRADOR");
            log.info("Usuario 'admin' creado con password por defecto (cambiarlo en produccion)");
        }
    }

    private void asegurarUsuarioPrestamista() {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM usuario WHERE username = 'prestamista'", Integer.class);
        if (count == null || count == 0) {
            String hash = PasswordHasher.hashear("prestamista123");
            jdbc.update(
                    "INSERT INTO usuario (nombre, apellido, username, password_hash, tipo_usuario) " +
                    "VALUES (?, ?, ?, ?, ?)",
                    "Prestamista", "Sistema", "prestamista", hash, "PRESTAMISTA");
            log.info("Usuario 'prestamista' creado con password por defecto (cambiarlo en produccion)");
        }
    }
}
