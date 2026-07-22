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
 * Shell del Prestamista — ventana contenedora con sidebar y área de contenido central.
 *
 * Misma arquitectura que BAdministradorView, con el sidebar reducido al alcance del Prestamista.
 * El Prestamista NO tiene acceso a: Usuarios del sistema, Dashboard, Auditoría.
 *
 * SRP: construye y muestra el shell + sidebar del Prestamista.
 * OCP: agregar opción = agregar entrada en getMenuItems(), sin modificar más código.
 */
@Component
public class BPrestamistaView implements Initializable {

    private static final Logger log = LoggerFactory.getLogger(BPrestamistaView.class);

    private final ApplicationContext ctx;
    private final NavigationManager  nav;
    private final SesionUsuario      sesion;

    @FXML private VBox       sidebar;
    @FXML private VBox       menuContainer;
    @FXML private StackPane  contentArea;
    @FXML private ImageView  imgLogo;
    @FXML private Label      lblSidebarUser;
    @FXML private Label      lblTopUser;

    private Button activeButton;
    private Stage  stage;

    public BPrestamistaView(ApplicationContext ctx,
                             NavigationManager nav,
                             SesionUsuario sesion) {
        this.ctx   = ctx;
        this.nav   = nav;
        this.sesion = sesion;
    }

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        cargarLogo();
        cargarInfoUsuario();
        construirMenuSidebar(getMenuItems());
    }

    public void mostrar() {
        try {
            FXMLLoader loader = new FXMLLoader(
                    getClass().getResource("/fxml/prestamista_shell.fxml"));
            loader.setControllerFactory(ctx::getBean);
            Parent root = loader.load();

            nav.registrarContentArea(contentArea);
            nav.navegarA(this::cargarPanelInicio);

            stage = new Stage();
            stage.setScene(new Scene(root, 1280, 780));
            stage.setTitle("Sistema Bibliotecario NUSEFA — Prestamista");
            stage.setMinWidth(900);
            stage.setMinHeight(600);
            stage.setOnCloseRequest(e -> cerrarSesion());
            stage.show();
            log.info("[Prestamista] Shell abierto");
        } catch (IOException e) {
            throw new RuntimeException("No se pudo cargar prestamista_shell.fxml", e);
        }
    }

    @FXML
    private void onToggleSidebar() {
        boolean visible = sidebar.isVisible();
        sidebar.setVisible(!visible);
        sidebar.setManaged(!visible);
    }

    /**
     * Sidebar del Prestamista: 7 opciones.
     * Sin Usuarios, Dashboard ni Auditoría — esos son exclusivos del Administrador.
     */
    private List<SidebarItem> getMenuItems() {
        return List.of(
            new SidebarItem("Inicio",           () -> nav.navegarA(this::cargarPanelInicio)),
            new SidebarItem("Préstamos",        () -> nav.navegarA(() -> cargarFxml("/fxml/prestamo_panel.fxml"))),
            new SidebarItem("Devoluciones",     () -> nav.navegarA(() -> cargarFxml("/fxml/devolucion_panel.fxml"))),
            new SidebarItem("Lectores",         () -> nav.navegarA(() -> cargarFxml("/fxml/lector_panel.fxml"))),
            new SidebarItem("Historial Lector", () -> nav.navegarA(() -> cargarFxml("/fxml/historial_panel.fxml"))),
            new SidebarItem("Reportes",         () -> nav.navegarA(() -> cargarFxml("/fxml/reporte_panel.fxml"))),
            new SidebarItem("Cerrar sesión",    this::cerrarSesion)
        );
    }

    private Node cargarPanelInicio() {
        return cargarFxml("/fxml/principal_panel.fxml");
    }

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
        items.forEach(item -> menuContainer.getChildren().add(crearBotonMenu(item)));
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
        if (activeButton != null) activeButton.getStyleClass().remove("active");
        btn.getStyleClass().add("active");
        activeButton = btn;
    }

    private Node buildPlaceholder(String ruta) {
        String nombre = ruta.substring(ruta.lastIndexOf('/') + 1)
                            .replace(".fxml", "")
                            .replace("_", " ")
                            .toUpperCase();
        Label titulo    = new Label("Panel en construcción");
        titulo.getStyleClass().add("placeholder-title");
        Label subtitulo = new Label(nombre);
        subtitulo.getStyleClass().add("placeholder-subtitle");
        VBox box = new VBox(16, titulo, subtitulo);
        box.setAlignment(Pos.CENTER);
        return box;
    }

    private void cerrarSesion() {
        log.info("[Prestamista] Cerrando sesión");
        sesion.cerrarSesion();
        if (stage != null) {
            stage.close();
            stage = null;
        }
        ctx.getBean(LoginView.class).mostrar();
    }
}
