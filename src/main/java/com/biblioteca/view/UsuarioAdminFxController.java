package com.biblioteca.view;

import java.net.URL;
import java.util.ResourceBundle;

import org.springframework.stereotype.Component;

import com.biblioteca.exception.BibliotecaException;
import com.biblioteca.model.Rol;
import com.biblioteca.model.Usuario;
import com.biblioteca.service.UsuarioAdminService;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.PropertyValueFactory;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RequiredArgsConstructor
@Component
public class UsuarioAdminFxController implements Initializable {

    private final UsuarioAdminService usuarioAdminService;

    @FXML private TableView<Usuario> tablaUsuarios;
    @FXML private TableColumn<Usuario, Integer> colId;
    @FXML private TableColumn<Usuario, String> colUsername;
    @FXML private TableColumn<Usuario, String> colNombre;
    @FXML private TableColumn<Usuario, String> colApellido;
    @FXML private TableColumn<Usuario, Rol> colRol;
    @FXML private TableColumn<Usuario, Boolean> colActivo;

    @FXML private TextField txtNombre;
    @FXML private TextField txtApellido;
    @FXML private TextField txtUsername;
    @FXML private TextField txtCelular;
    @FXML private ComboBox<Rol> cmbRol;
    @FXML private PasswordField pwdNueva;

    @FXML private Button btnGuardar;
    @FXML private Button btnDesactivar;
    @FXML private Button btnActivar;
    @FXML private Button btnCambiarPassword;
    @FXML private Button btnLimpiar;
    @FXML private Label lblEstado;

    private final ObservableList<Usuario> datos = FXCollections.observableArrayList();
    private Usuario seleccionado;

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        configurarTabla();
        cmbRol.setItems(FXCollections.observableArrayList(Rol.values()));
        tablaUsuarios.setItems(datos);
        tablaUsuarios.getSelectionModel().selectedItemProperty()
                .addListener((obs, old, nuevo) -> cargarSeleccion(nuevo));
        limpiarFormulario();
        recargarTabla();
    }

    private void configurarTabla() {
        colId.setCellValueFactory(new PropertyValueFactory<>("idUsuario"));
        colUsername.setCellValueFactory(new PropertyValueFactory<>("username"));
        colNombre.setCellValueFactory(new PropertyValueFactory<>("nombre"));
        colApellido.setCellValueFactory(new PropertyValueFactory<>("apellido"));
        colRol.setCellValueFactory(new PropertyValueFactory<>("tipoUsuario"));
        colActivo.setCellValueFactory(new PropertyValueFactory<>("activo"));
    }

    @FXML
    private void onGuardar() {
        try {
            if (seleccionado == null) {
                crearUsuario();
            } else {
                editarUsuario();
            }
            mostrarExito("Usuario guardado correctamente.");
            limpiarFormulario();
            recargarTabla();
        } catch (BibliotecaException e) {
            mostrarError(e.getMessage());
        }
    }

    private void crearUsuario() {
        Usuario nuevo = new Usuario();
        nuevo.setNombre(txtNombre.getText());
        nuevo.setApellido(txtApellido.getText());
        nuevo.setUsername(txtUsername.getText());
        nuevo.setTipoUsuario(cmbRol.getValue());
        nuevo.setCelular(vacioANull(txtCelular.getText()));
        usuarioAdminService.crear(nuevo, pwdNueva.getText());
    }

    private void editarUsuario() {
        usuarioAdminService.editar(
                seleccionado.getIdUsuario(),
                txtNombre.getText(),
                txtApellido.getText(),
                cmbRol.getValue(),
                txtCelular.getText());
    }

    @FXML
    private void onDesactivar() {
        if (seleccionado == null) {
            mostrarError("Seleccione un usuario de la tabla.");
            return;
        }
        try {
            usuarioAdminService.desactivar(seleccionado.getIdUsuario());
            mostrarExito("Usuario desactivado correctamente.");
            limpiarFormulario();
            recargarTabla();
        } catch (BibliotecaException e) {
            mostrarError(e.getMessage());
        }
    }

    @FXML
    private void onActivar() {
        if (seleccionado == null) {
            mostrarError("Seleccione un usuario de la tabla.");
            return;
        }
        try {
            usuarioAdminService.activar(seleccionado.getIdUsuario());
            mostrarExito("Usuario activado correctamente.");
            limpiarFormulario();
            recargarTabla();
        } catch (BibliotecaException e) {
            mostrarError(e.getMessage());
        }
    }

    @FXML
    private void onCambiarPassword() {
        if (seleccionado == null) {
            mostrarError("Seleccione un usuario de la tabla.");
            return;
        }
        CambiarPasswordDialog.mostrar(seleccionado.getUsername()).ifPresent(nuevaPassword -> {
            try {
                usuarioAdminService.cambiarPassword(seleccionado.getIdUsuario(), nuevaPassword);
                mostrarExito("Contraseña actualizada correctamente.");
            } catch (BibliotecaException e) {
                mostrarError(e.getMessage());
            }
        });
    }

    @FXML
    private void onLimpiar() {
        limpiarFormulario();
    }

    private void cargarSeleccion(Usuario usuario) {
        seleccionado = usuario;
        boolean hay = usuario != null;

        txtNombre.setText(hay ? usuario.getNombre() : "");
        txtApellido.setText(hay ? usuario.getApellido() : "");
        txtUsername.setText(hay ? usuario.getUsername() : "");
        cmbRol.setValue(hay ? usuario.getTipoUsuario() : null);
        txtCelular.setText(hay && usuario.getCelular() != null ? usuario.getCelular() : "");

        // El campo de password del formulario principal solo aplica al crear un usuario nuevo.
        pwdNueva.clear();
        pwdNueva.setDisable(hay);
        // El username es la credencial de login: editable solo en modo alta (sin selección).
        txtUsername.setDisable(hay);

        btnDesactivar.setDisable(!hay || !usuario.isActivo());
        btnActivar.setDisable(!hay || usuario.isActivo());
        btnCambiarPassword.setDisable(!hay);
    }

    private void limpiarFormulario() {
        seleccionado = null;
        txtNombre.clear();
        txtApellido.clear();
        txtUsername.clear();
        txtUsername.setDisable(false);
        txtCelular.clear();
        cmbRol.setValue(null);
        pwdNueva.clear();
        pwdNueva.setDisable(false);
        btnDesactivar.setDisable(true);
        btnActivar.setDisable(true);
        btnCambiarPassword.setDisable(true);
        tablaUsuarios.getSelectionModel().clearSelection();
    }

    private void recargarTabla() {
        datos.setAll(usuarioAdminService.listarTodos());
    }

    private static String vacioANull(String valor) {
        return (valor == null || valor.isBlank()) ? null : valor.trim();
    }

    private void mostrarError(String msg) {
        lblEstado.getStyleClass().setAll("label-error");
        lblEstado.setText(msg);
    }

    private void mostrarExito(String msg) {
        lblEstado.getStyleClass().setAll("label-success");
        lblEstado.setText(msg);
    }
}
