package com.biblioteca.view;

import java.io.IOException;
import java.net.URL;
import java.util.List;
import java.util.ResourceBundle;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import com.biblioteca.session.SesionUsuario;

import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/**
 * Shell del Administrador — ventana contenedora con sidebar y área de contenido central.
 *
 * Esta clase cumple dos roles:
 *  1. Bean Spring (@Component): se obtiene del contexto y su método mostrar() abre la ventana.
 *  2. Controlador FXML (Initializable): FXMLLoader inyecta los @FXML fields y llama initialize().
 *
 * SRP: construye y muestra el shell + sidebar. Cada panel de contenido tiene su propio controller.
 * OCP: agregar una opción al sidebar = agregar una entrada en getMenuItems(). Sin modificar más código.
 * DIP: depende de NavigationManager y SesionUsuario (abstracciones Spring), no de implementaciones.
 */
@Component
public class BAdministradorView implements Initializable {

    private static final Logger log = LoggerFactory.getLogger(BAdministradorView.class);

    // ── Dependencias Spring ────────────────────────────────────────────────
    private final ApplicationContext ctx;
    private final NavigationManager  nav;
    private final SesionUsuario      sesion;

    // ── Campos FXML inyectados por FXMLLoader ──────────────────────────────
    @FXML private VBox       sidebar;
    @FXML private VBox       menuContainer;
    @FXML private StackPane  contentArea;
    @FXML private ImageView  imgLogo;
    @FXML private Label      lblSidebarUser;
    @FXML private Label      lblTopUser;

    private Button activeButton;
    private Stage  stage;

    public BAdministradorView(ApplicationContext ctx,
                               NavigationManager nav,
                               SesionUsuario sesion) {
        this.ctx   = ctx;
        this.nav   = nav;
        this.sesion = sesion;
    }

    // ── Initializable ──────────────────────────────────────────────────────

    /**
     * Llamado por FXMLLoader después de inyectar los @FXML fields.
     * Construye el sidebar con los botones del menú del Administrador.
     */
    @Override
    public void initialize(URL url, ResourceBundle rb) {
        cargarLogo();
        cargarInfoUsuario();
        construirMenuSidebar(getMenuItems());
    }

    // ── API pública ────────────────────────────────────────────────────────

    /**
     * Carga admin_shell.fxml, crea la Stage y muestra la ventana del Administrador.
     * También registra el área de contenido en NavigationManager y navega al panel Inicio.
     */
    public void mostrar() {
        try {
            FXMLLoader loader = new FXMLLoader(
                    getClass().getResource("/fxml/admin_shell.fxml"));
            // FXMLLoader usa ctx::getBean → este mismo singleton como controller
            loader.setControllerFactory(ctx::getBean);
            Parent root = loader.load();
            // Después de load(), @FXML fields están inyectados e initialize() fue llamado

            nav.registrarContentArea(contentArea);
            nav.navegarA(this::cargarPanelInicio);

            stage = new Stage();
            stage.setScene(new Scene(root, 1280, 780));
            stage.setTitle("Sistema Bibliotecario NUSEFA — Administrador");
            stage.setMinWidth(900);
            stage.setMinHeight(600);
            stage.setOnCloseRequest(e -> cerrarSesion());
            stage.show();
            log.info("[Admin] Shell abierto");
        } catch (IOException e) {
            throw new RuntimeException("No se pudo cargar admin_shell.fxml", e);
        }
    }

    // ── Acciones FXML ──────────────────────────────────────────────────────

    @FXML
    private void onToggleSidebar() {
        boolean visible = sidebar.isVisible();
        sidebar.setVisible(!visible);
        sidebar.setManaged(!visible);
    }

    // ── Menú del Administrador ─────────────────────────────────────────────

    /**
     * Define las opciones del sidebar del Administrador.
     * OCP: agregar una opción = agregar una entrada aquí, sin modificar la lógica de render.
     * List.of() — lista inmutable, no puede mutar en runtime.
     */
    private List<SidebarItem> getMenuItems() {
        return List.of(
            new SidebarItem("Inicio",        () -> nav.navegarA(this::cargarPanelInicio)),
            new SidebarItem("Libros",        () -> nav.navegarA(() -> cargarFxml("/fxml/libro_panel.fxml"))),
            new SidebarItem("Autores",       () -> nav.navegarA(() -> cargarFxml("/fxml/autor_panel.fxml"))),
            new SidebarItem("Editoriales",   () -> nav.navegarA(() -> cargarFxml("/fxml/editorial_panel.fxml"))),
            new SidebarItem("Usuarios",      () -> nav.navegarA(() -> cargarFxml("/fxml/usuario_admin_panel.fxml"))),
            new SidebarItem("Lectores",      () -> nav.navegarA(() -> cargarFxml("/fxml/lector_panel.fxml"))),
            new SidebarItem("Dashboard",     () -> nav.navegarA(() -> cargarFxml("/fxml/dashboard_panel.fxml"))),
            new SidebarItem("Auditoría",     () -> nav.navegarA(() -> cargarFxml("/fxml/auditoria_panel.fxml"))),
            new SidebarItem("Reportes",      () -> nav.navegarA(() -> cargarFxml("/fxml/reporte_panel.fxml"))),
            new SidebarItem("Cerrar sesión", this::cerrarSesion)
        );
    }

    // ── Carga de paneles ───────────────────────────────────────────────────

    private Node cargarPanelInicio() {
        return cargarFxml("/fxml/principal_panel.fxml");
    }

    /**
     * Carga un panel FXML. Si el archivo no existe o hay error, retorna un placeholder.
     * Carga perezosa: solo se ejecuta cuando el usuario hace clic en el menú correspondiente.
     */
    private Node cargarFxml(String ruta) {
        URL resource = getClass().getResource(ruta);
        if (resource == null) {
            return buildPlaceholder(ruta);
        }
        try {
            FXMLLoader loader = new FXMLLoader(resource);
            loader.setControllerFactory(ctx::getBean);
            return loader.load();
        } catch (IOException e) {
            log.error("Error cargando panel FXML [{}]: {}", ruta, e.getMessage());
            return buildPlaceholder(ruta);
        }
    }

    // ── Helpers privados ───────────────────────────────────────────────────

    private void cargarLogo() {
        URL logoUrl = getClass().getResource("/images/icono-biblioteca.png");
        if (logoUrl != null) {
            imgLogo.setImage(new Image(logoUrl.toExternalForm()));
        }
    }

    private void cargarInfoUsuario() {
        sesion.getUsuarioActual().ifPresent(u -> {
            String nombreCompleto = u.getNombreCompleto();
            lblSidebarUser.setText(nombreCompleto);
            lblTopUser.setText(nombreCompleto + "   [" + u.getTipoUsuario() + "]");
        });
    }

    private void construirMenuSidebar(List<SidebarItem> items) {
        menuContainer.getChildren().clear();
        items.forEach(item -> {
            Button btn = crearBotonMenu(item);
            menuContainer.getChildren().add(btn);
        });
        // Activar el primer botón por defecto
        if (!menuContainer.getChildren().isEmpty()) {
            Button primero = (Button) menuContainer.getChildren().get(0);
            activarBoton(primero);
        }
    }

    private Button crearBotonMenu(SidebarItem item) {
        Button btn = new Button(item.etiqueta());
        btn.getStyleClass().add("menu-button");
        btn.setMaxWidth(Double.MAX_VALUE);
        btn.setOnAction(e -> {
            activarBoton(btn);
            item.accion().run();
        });
        return btn;
    }

    private void activarBoton(Button btn) {
        if (activeButton != null) {
            activeButton.getStyleClass().remove("active");
        }
        btn.getStyleClass().add("active");
        activeButton = btn;
    }

    /** Muestra un placeholder para paneles no implementados aún. */
    private Node buildPlaceholder(String ruta) {
        String nombre = ruta.substring(ruta.lastIndexOf('/') + 1)
                            .replace(".fxml", "")
                            .replace("_", " ")
                            .toUpperCase();
        Label titulo = new Label("Panel en construcción");
        titulo.getStyleClass().add("placeholder-title");
        Label subtitulo = new Label(nombre);
        subtitulo.getStyleClass().add("placeholder-subtitle");
        VBox box = new VBox(16, titulo, subtitulo);
        box.setAlignment(Pos.CENTER);
        return box;
    }

    private void cerrarSesion() {
        log.info("[Admin] Cerrando sesión");
        sesion.cerrarSesion();
        if (stage != null) {
            stage.close();
            stage = null;
        }
        ctx.getBean(LoginView.class).mostrar();
    }
}
