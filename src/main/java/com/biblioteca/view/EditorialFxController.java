package com.biblioteca.view;

import java.net.URL;
import java.util.ResourceBundle;

import org.springframework.stereotype.Component;

import com.biblioteca.exception.BibliotecaException;
import com.biblioteca.model.Editorial;
import com.biblioteca.service.EditorialService;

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
public class EditorialFxController implements Initializable {

    private final EditorialService editorialService;

    @FXML private TableView<Editorial> tablaEditoriales;
    @FXML private TableColumn<Editorial, Integer> colId;
    @FXML private TableColumn<Editorial, String> colNombre;
    @FXML private TextField txtNombre;
    @FXML private Button btnGuardar;
    @FXML private Button btnEliminar;
    @FXML private Button btnLimpiar;
    @FXML private Label lblEstado;

    private final ObservableList<Editorial> datos = FXCollections.observableArrayList();
    private Editorial seleccionado;

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        colId.setCellValueFactory(new PropertyValueFactory<>("idEditorial"));
        colNombre.setCellValueFactory(new PropertyValueFactory<>("nombre"));
        tablaEditoriales.setItems(datos);
        tablaEditoriales.getSelectionModel().selectedItemProperty()
                .addListener((obs, old, nuevo) -> cargarSeleccion(nuevo));
        recargarTabla();
    }

    @FXML
    private void onGuardar() {
        try {
            Editorial editorial = (seleccionado != null) ? seleccionado : new Editorial();
            editorial.setNombre(txtNombre.getText());
            editorialService.guardar(editorial);
            mostrarExito("Editorial guardada correctamente.");
            limpiarFormulario();
            recargarTabla();
        } catch (BibliotecaException e) {
            mostrarError(e.getMessage());
        }
    }

    @FXML
    private void onEliminar() {
        if (seleccionado == null) {
            mostrarError("Seleccione una editorial de la tabla.");
            return;
        }
        try {
            editorialService.eliminar(seleccionado.getIdEditorial());
            mostrarExito("Editorial eliminada correctamente.");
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

    private void cargarSeleccion(Editorial editorial) {
        seleccionado = editorial;
        txtNombre.setText(editorial != null ? editorial.getNombre() : "");
    }

    private void limpiarFormulario() {
        seleccionado = null;
        txtNombre.clear();
        tablaEditoriales.getSelectionModel().clearSelection();
    }

    private void recargarTabla() {
        datos.setAll(editorialService.listarTodos());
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
