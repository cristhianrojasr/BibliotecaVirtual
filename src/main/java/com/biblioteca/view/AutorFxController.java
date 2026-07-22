package com.biblioteca.view;

import java.net.URL;
import java.util.ResourceBundle;

import org.springframework.stereotype.Component;

import com.biblioteca.exception.BibliotecaException;
import com.biblioteca.model.Autor;
import com.biblioteca.service.AutorService;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.PropertyValueFactory;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RequiredArgsConstructor
@Component
public class AutorFxController implements Initializable {

    private final AutorService autorService;

    @FXML private TableView<Autor> tablaAutores;
    @FXML private TableColumn<Autor, Integer> colId;
    @FXML private TableColumn<Autor, String> colNombre;
    @FXML private TextField txtNombre;
    @FXML private Button btnGuardar;
    @FXML private Button btnEliminar;
    @FXML private Button btnLimpiar;
    @FXML private Label lblEstado;

    private final ObservableList<Autor> datos = FXCollections.observableArrayList();
    private Autor seleccionado;

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        colId.setCellValueFactory(new PropertyValueFactory<>("idAutor"));
        colNombre.setCellValueFactory(new PropertyValueFactory<>("nombre"));
        tablaAutores.setItems(datos);
        tablaAutores.getSelectionModel().selectedItemProperty()
                .addListener((obs, old, nuevo) -> cargarSeleccion(nuevo));
        recargarTabla();
    }

    @FXML
    private void onGuardar() {
        try {
            Autor autor = (seleccionado != null) ? seleccionado : new Autor();
            autor.setNombre(txtNombre.getText());
            autorService.guardar(autor);
            mostrarExito("Autor guardado correctamente.");
            limpiarFormulario();
            recargarTabla();
        } catch (BibliotecaException e) {
            mostrarError(e.getMessage());
        }
    }

    @FXML
    private void onEliminar() {
        if (seleccionado == null) {
            mostrarError("Seleccione un autor de la tabla.");
            return;
        }
        try {
            autorService.eliminar(seleccionado.getIdAutor());
            mostrarExito("Autor eliminado correctamente.");
            limpiarFormulario();
            recargarTabla();
        } catch (BibliotecaException e) {
            mostrarError(e.getMessage());
        }
    }

    @FXML
    private void onLimpiar() {
        limpiarFormulario();
    }

    private void cargarSeleccion(Autor autor) {
        seleccionado = autor;
        txtNombre.setText(autor != null ? autor.getNombre() : "");
    }

    private void limpiarFormulario() {
        seleccionado = null;
        txtNombre.clear();
        tablaAutores.getSelectionModel().clearSelection();
    }

    private void recargarTabla() {
        datos.setAll(autorService.listarTodos());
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
