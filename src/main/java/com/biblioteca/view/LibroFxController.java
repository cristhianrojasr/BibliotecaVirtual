package com.biblioteca.view;

import java.net.URL;
import java.util.ResourceBundle;

import org.springframework.stereotype.Component;

import com.biblioteca.exception.BibliotecaException;
import com.biblioteca.model.Autor;
import com.biblioteca.model.Editorial;
import com.biblioteca.model.Libro;
import com.biblioteca.service.AutorService;
import com.biblioteca.service.EditorialService;
import com.biblioteca.service.LibroService;

import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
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
public class LibroFxController implements Initializable {

    private final LibroService libroService;
    private final AutorService autorService;
    private final EditorialService editorialService;

    // Filtros
    @FXML private TextField txtFiltroTitulo;
    @FXML private TextField txtFiltroAutor;
    @FXML private TextField txtFiltroEditorial;
    @FXML private TextField txtFiltroArea;
    @FXML private TextField txtFiltroIsbn;
    @FXML private Button btnBuscar;
    @FXML private Button btnLimpiarFiltros;

    // Tabla
    @FXML private TableView<Libro> tablaLibros;
    @FXML private TableColumn<Libro, Integer> colId;
    @FXML private TableColumn<Libro, String> colTitulo;
    @FXML private TableColumn<Libro, String> colAutor;
    @FXML private TableColumn<Libro, String> colEditorial;
    @FXML private TableColumn<Libro, String> colIsbn;
    @FXML private TableColumn<Libro, Boolean> colDisponible;

    // Formulario
    @FXML private TextField txtTitulo;
    @FXML private TextField txtSubtitulo;
    @FXML private TextField txtIsbn;
    @FXML private TextField txtArea;
    @FXML private ComboBox<Autor> cmbAutor;
    @FXML private DatePicker dpFechaEdicion;
    @FXML private ComboBox<Editorial> cmbEditorial;
    @FXML private TextField txtEdicion;
    @FXML private TextField txtIdioma;
    @FXML private TextField txtPaginas;
    @FXML private CheckBox chkDisponible;
    @FXML private Button btnGuardar;
    @FXML private Button btnEliminar;
    @FXML private Button btnLimpiar;
    @FXML private Label lblEstado;

    private final ObservableList<Libro> datos = FXCollections.observableArrayList();
    private Libro seleccionado;

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        configurarTabla();
        cargarCombos();
        tablaLibros.setItems(datos);
        tablaLibros.getSelectionModel().selectedItemProperty()
                .addListener((obs, old, nuevo) -> cargarSeleccion(nuevo));
        recargarTabla();
    }

    private void configurarTabla() {
        colId.setCellValueFactory(new PropertyValueFactory<>("idLibro"));
        colTitulo.setCellValueFactory(new PropertyValueFactory<>("titulo"));
        colIsbn.setCellValueFactory(new PropertyValueFactory<>("isbn"));
        colDisponible.setCellValueFactory(new PropertyValueFactory<>("disponible"));
        colAutor.setCellValueFactory(data -> new SimpleStringProperty(
                data.getValue().getAutor() != null ? data.getValue().getAutor().getNombre() : ""));
        colEditorial.setCellValueFactory(data -> new SimpleStringProperty(
                data.getValue().getEditorial() != null ? data.getValue().getEditorial().getNombre() : ""));
    }

    private void cargarCombos() {
        cmbAutor.setItems(FXCollections.observableArrayList(autorService.listarTodos()));
        cmbEditorial.setItems(FXCollections.observableArrayList(editorialService.listarTodos()));
    }

    @FXML
    private void onBuscar() {
        datos.setAll(libroService.buscar(
                txtFiltroTitulo.getText(), txtFiltroAutor.getText(),
                txtFiltroEditorial.getText(), txtFiltroArea.getText(), txtFiltroIsbn.getText()));
    }

    @FXML
    private void onLimpiarFiltros() {
        txtFiltroTitulo.clear();
        txtFiltroAutor.clear();
        txtFiltroEditorial.clear();
        txtFiltroArea.clear();
        txtFiltroIsbn.clear();
        recargarTabla();
    }

    @FXML
    private void onGuardar() {
        try {
            Libro libro = (seleccionado != null) ? seleccionado : new Libro();
            libro.setTitulo(txtTitulo.getText());
            libro.setSubtitulo(vacioANull(txtSubtitulo.getText()));
            libro.setIsbn(vacioANull(txtIsbn.getText()));
            libro.setArea(vacioANull(txtArea.getText()));
            libro.setAutor(cmbAutor.getValue());
            libro.setFechaEdicion(dpFechaEdicion.getValue());
            libro.setEditorial(cmbEditorial.getValue());
            libro.setEdicion(vacioANull(txtEdicion.getText()));
            libro.setIdioma(vacioANull(txtIdioma.getText()));
            libro.setPaginas(parsearPaginas(txtPaginas.getText()));
            libro.setDisponible(chkDisponible.isSelected());

            libroService.guardar(libro);
            mostrarExito("Libro guardado correctamente.");
            limpiarFormulario();
            recargarTabla();
        } catch (BibliotecaException e) {
            mostrarError(e.getMessage());
        } catch (NumberFormatException e) {
            mostrarError("El número de páginas debe ser un valor numérico.");
        }
    }

    @FXML
    private void onEliminar() {
        if (seleccionado == null) {
            mostrarError("Seleccione un libro de la tabla.");
            return;
        }
        try {
            libroService.eliminar(seleccionado.getIdLibro());
            mostrarExito("Libro eliminado correctamente.");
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

    private void cargarSeleccion(Libro libro) {
        seleccionado = libro;
        if (libro == null) {
            return;
        }
        txtTitulo.setText(libro.getTitulo());
        txtSubtitulo.setText(libro.getSubtitulo());
        txtIsbn.setText(libro.getIsbn());
        txtArea.setText(libro.getArea());
        cmbAutor.setValue(libro.getAutor());
        dpFechaEdicion.setValue(libro.getFechaEdicion());
        cmbEditorial.setValue(libro.getEditorial());
        txtEdicion.setText(libro.getEdicion());
        txtIdioma.setText(libro.getIdioma());
        txtPaginas.setText(libro.getPaginas() != null ? String.valueOf(libro.getPaginas()) : "");
        chkDisponible.setSelected(libro.isDisponible());
    }

    private void limpiarFormulario() {
        seleccionado = null;
        txtTitulo.clear();
        txtSubtitulo.clear();
        txtIsbn.clear();
        txtArea.clear();
        cmbAutor.setValue(null);
        dpFechaEdicion.setValue(null);
        cmbEditorial.setValue(null);
        txtEdicion.clear();
        txtIdioma.clear();
        txtPaginas.clear();
        chkDisponible.setSelected(true);
        tablaLibros.getSelectionModel().clearSelection();
    }

    private void recargarTabla() {
        datos.setAll(libroService.listarTodos());
    }

    private static String vacioANull(String valor) {
        return (valor == null || valor.isBlank()) ? null : valor.trim();
    }

    private static Integer parsearPaginas(String texto) {
        return (texto == null || texto.isBlank()) ? null : Integer.valueOf(texto.trim());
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
