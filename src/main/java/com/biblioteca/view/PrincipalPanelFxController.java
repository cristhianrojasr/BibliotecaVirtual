package com.biblioteca.view;

import java.net.URL;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.ResourceBundle;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.biblioteca.session.SesionUsuario;

import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.Label;

/**
 * Controlador FXML del panel de bienvenida (Inicio).
 *
 * Se muestra al abrir ambas shells (Admin y Prestamista) y al hacer clic en "Inicio".
 * Muestra el nombre del usuario activo, la fecha actual y 4 estadísticas en tiempo real
 * consultadas directamente contra la BD via JdbcTemplate.
 *
 * Las estadísticas estarán en 0 hasta que se carguen datos en las fases posteriores
 * (Fases 4, 6, 7). La consulta usa try-catch para no fallar si alguna tabla no existe.
 */
@Component
public class PrincipalPanelFxController implements Initializable {

    private static final Logger log = LoggerFactory.getLogger(PrincipalPanelFxController.class);

    @FXML private Label lblBienvenida;
    @FXML private Label lblFecha;
    @FXML private Label lblRol;
    @FXML private Label lblTotalLibros;
    @FXML private Label lblLectoresActivos;
    @FXML private Label lblPrestamosActivos;
    @FXML private Label lblUsuariosActivos;

    private final SesionUsuario sesion;
    private final JdbcTemplate  jdbc;

    public PrincipalPanelFxController(SesionUsuario sesion, DataSource dataSource) {
        this.sesion = sesion;
        this.jdbc   = new JdbcTemplate(dataSource);
    }

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        // Información del usuario activo
        sesion.getUsuarioActual().ifPresent(u -> {
            lblBienvenida.setText("Bienvenido, " + u.getNombreCompleto());
            lblRol.setText("Rol activo: " + u.getTipoUsuario().name());
        });

        // Fecha actual en español (formato: lunes, 21 de julio de 2026)
        lblFecha.setText(LocalDate.now().format(
                DateTimeFormatter.ofPattern("EEEE, dd 'de' MMMM 'de' yyyy",
                        new Locale("es", "PE"))
        ));

        // Estadísticas — consultadas directamente; muestran "—" si hay error
        lblTotalLibros.setText(    contarRegistros("SELECT COUNT(*) FROM libro"));
        lblLectoresActivos.setText(contarRegistros("SELECT COUNT(*) FROM lector WHERE activo = true"));
        lblPrestamosActivos.setText(contarRegistros("SELECT COUNT(*) FROM prestamo WHERE estado = 'ACTIVO'"));
        lblUsuariosActivos.setText(contarRegistros("SELECT COUNT(*) FROM usuario WHERE activo = true"));
    }

    /** Ejecuta un COUNT(*) y retorna el resultado como String, o "—" si hay error. */
    private String contarRegistros(String sql) {
        try {
            Integer count = jdbc.queryForObject(sql, Integer.class);
            return count != null ? String.valueOf(count) : "0";
        } catch (Exception e) {
            log.debug("No se pudo obtener estadística [{}]: {}", sql, e.getMessage());
            return "—";
        }
    }
}
