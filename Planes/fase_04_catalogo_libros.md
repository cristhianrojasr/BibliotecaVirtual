# Fase 4 — Gestión del Catálogo de Libros

> **Estado**: ⬜ Pendiente  
> **Depende de**: Fase 3 (shell de ventanas con navegación)  
> **Objetivo**: CRUD completo de libros, autores y editoriales. Búsqueda avanzada con hasta 5 filtros combinables (título, autor, editorial, área, ISBN). Solo accesible para ADMINISTRADOR.

---

## 1. Archivos a Crear

```
src/main/java/com/biblioteca/
├── model/
│   ├── Autor.java                         @Entity tabla autor
│   ├── Editorial.java                     @Entity tabla editorial
│   └── Libro.java                         @Entity tabla libro (@ManyToOne Autor, @ManyToOne Editorial)
├── repository/
│   ├── AutorRepository.java               CRUD + búsqueda por nombre
│   ├── EditorialRepository.java           CRUD + búsqueda por nombre
│   └── LibroRepository.java               CRUD + búsqueda avanzada JPQL (5 filtros)
├── service/
│   ├── AutorService.java                  CRUD + no eliminar si tiene libros
│   ├── EditorialService.java              CRUD + no eliminar si tiene libros
│   └── LibroService.java                  CRUD + no eliminar si está prestado + buscarAvanzado
├── exception/
│   ├── EntidadDuplicadaException.java     nombre/isbn ya existen
│   ├── EntidadEnUsoException.java         autor/editorial con libros, o libro prestado
│   └── ValidacionException.java           datos inválidos (isbn vacío, páginas negativas, etc.)
└── view/
    ├── LibroFxController.java             controlador FXML del panel de libros
    ├── AutorFxController.java             controlador FXML del panel de autores
    ├── EditorialFxController.java         controlador FXML del panel de editoriales

src/main/resources/fxml/
    ├── libro_panel.fxml                   tabla (60%) + formulario (40%) + filtros búsqueda
    ├── autor_panel.fxml                   tabla + formulario CRUD simple
    └── editorial_panel.fxml              tabla + formulario CRUD simple
```

---

## 2. Principios SOLID Aplicados

### SRP — Single Responsibility Principle
- `AutorService`, `EditorialService`, `LibroService`: tres servicios separados. Cada uno gestiona solo su entidad. No existe un `CatalogoService` genérico que lo mezcle todo.
- `LibroRepository` solo define contratos de persistencia — no contiene lógica de negocio.

### OCP — Open/Closed Principle
- `buscarAvanzado()` usa JPQL con parámetros opcionales (`IS NULL OR ...`) — agregar un 6to filtro en el futuro requiere modificar solo la query, no la firma del servicio.
- Los validadores de entidad pueden extenderse sin modificar el servicio.

### LSP — Liskov Substitution Principle
- `AutorRepository` y `EditorialRepository` extienden `JpaRepository<T, Integer>` — cualquier implementación Spring Data satisface el contrato sin romper el servicio.

### DIP — Dependency Inversion Principle
- `LibroService` depende de `LibroRepository`, `AutorRepository` y `EditorialRepository` (interfaces) — inyectados por constructor. Nunca instanciados con `new`.

### ISP — Interface Segregation Principle
- `LibroService` no expone métodos de `AutorService`. El controlador de libros inyecta ambos servicios por separado; no existe una interfaz "dios" que los agrupe.

---

## 3. Detalle de Implementación

### 3.1 `model/Autor.java`

```java
@Entity
@Table(name = "autor")
public class Autor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_autor")
    private Integer idAutor;

    @Column(name = "nombre", nullable = false, unique = true, length = 150)
    private String nombre;

    // Relación inversa — solo para validar "autor con libros" antes de eliminar
    @OneToMany(mappedBy = "autor", fetch = FetchType.LAZY)
    private List<Libro> libros = new ArrayList<>();

    // Getters; no setter de idAutor (autogenerado)
}
```

### 3.2 `model/Editorial.java`

Estructura idéntica a `Autor` con campo `nombre` único.

### 3.3 `model/Libro.java`

```java
@Entity
@Table(name = "libro")
public class Libro {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_libro")
    private Integer idLibro;

    @Column(name = "titulo", nullable = false, length = 300)
    private String titulo;

    @Column(name = "isbn", unique = true, length = 20)
    private String isbn;          // nullable — no todos los libros tienen ISBN

    @Column(name = "area", length = 100)
    private String area;          // Ej: "Ciencias", "Historia", "Literatura"

    @Column(name = "paginas")
    private Integer paginas;

    @Column(name = "anio_publicacion", name = "anio_publicacion")
    private Integer anioPublicacion;

    @Column(name = "disponible", nullable = false)
    private boolean disponible = true;   // true = en estante, false = prestado

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_autor", nullable = false)
    private Autor autor;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_editorial", nullable = false)
    private Editorial editorial;

    // Getters/setters para todos los campos excepto idLibro
}
```

### 3.4 `repository/LibroRepository.java`

```java
public interface LibroRepository extends JpaRepository<Libro, Integer> {

    // Búsqueda avanzada: todos los filtros son opcionales y combinables
    // Si el parámetro es null → el filtro se ignora (IS NULL OR ...)
    @Query("""
        SELECT l FROM Libro l
        JOIN l.autor a
        JOIN l.editorial e
        WHERE (:titulo    IS NULL OR LOWER(l.titulo)   LIKE LOWER(CONCAT('%', :titulo, '%')))
          AND (:autor     IS NULL OR LOWER(a.nombre)   LIKE LOWER(CONCAT('%', :autor, '%')))
          AND (:editorial IS NULL OR LOWER(e.nombre)   LIKE LOWER(CONCAT('%', :editorial, '%')))
          AND (:area      IS NULL OR LOWER(l.area)     LIKE LOWER(CONCAT('%', :area, '%')))
          AND (:isbn      IS NULL OR l.isbn            = :isbn)
        ORDER BY l.titulo ASC
        """)
    List<Libro> buscarAvanzado(
        @Param("titulo")    String titulo,
        @Param("autor")     String autor,
        @Param("editorial") String editorial,
        @Param("area")      String area,
        @Param("isbn")      String isbn
    );

    Optional<Libro> findByIsbn(String isbn);

    // Para validar "libro prestado" antes de eliminar (Fase 7)
    boolean existsByAutorAndDisponibleFalse(Autor autor);
    
    // Cantidad de libros por autor — para estadísticas y validaciones
    long countByAutor(Autor autor);
    long countByEditorial(Editorial editorial);
}
```

### 3.5 `repository/AutorRepository.java`

```java
public interface AutorRepository extends JpaRepository<Autor, Integer> {
    Optional<Autor> findByNombreIgnoreCase(String nombre);
    List<Autor> findByNombreContainingIgnoreCase(String nombre);
    boolean existsByNombreIgnoreCase(String nombre);
}
```

### 3.6 `service/LibroService.java`

```java
@Service
@Transactional
public class LibroService {

    private final LibroRepository libroRepository;
    private final AutorRepository autorRepository;
    private final EditorialRepository editorialRepository;

    public LibroService(LibroRepository libroRepository,
                        AutorRepository autorRepository,
                        EditorialRepository editorialRepository) {
        this.libroRepository = libroRepository;
        this.autorRepository = autorRepository;
        this.editorialRepository = editorialRepository;
    }

    @Transactional(readOnly = true)
    public List<Libro> buscarAvanzado(String titulo, String autor,
                                       String editorial, String area, String isbn) {
        // Normalizar: cadenas vacías → null para que el filtro JPQL las ignore
        return libroRepository.buscarAvanzado(
            nullIfBlank(titulo),
            nullIfBlank(autor),
            nullIfBlank(editorial),
            nullIfBlank(area),
            nullIfBlank(isbn)
        );
    }

    @Transactional(readOnly = true)
    public List<Libro> listarTodos() {
        return libroRepository.findAll();
    }

    public Libro guardar(Libro libro) {
        validarLibro(libro);
        // Verificar ISBN único (si se provee)
        Optional.ofNullable(libro.getIsbn())
            .filter(isbn -> !isbn.isBlank())
            .flatMap(libroRepository::findByIsbn)
            .filter(existente -> !existente.getIdLibro().equals(libro.getIdLibro()))
            .ifPresent(dup -> { throw new EntidadDuplicadaException("ISBN ya registrado: " + dup.getIsbn()); });

        return libroRepository.save(libro);
    }

    /**
     * Soft-eliminación no aplica a Libro (tiene id propio sin activo).
     * No se permite eliminar un libro que esté actualmente prestado.
     */
    public void eliminar(Integer idLibro) {
        Libro libro = libroRepository.findById(idLibro)
            .orElseThrow(() -> new EntidadDuplicadaException("Libro no encontrado: " + idLibro));

        if (!libro.isDisponible()) {
            throw new EntidadEnUsoException("No se puede eliminar: el libro está actualmente prestado.");
        }

        libroRepository.delete(libro);
    }

    private void validarLibro(Libro libro) {
        if (libro.getTitulo() == null || libro.getTitulo().isBlank()) {
            throw new ValidacionException("El título del libro es obligatorio.");
        }
        if (libro.getAutor() == null) {
            throw new ValidacionException("El autor es obligatorio.");
        }
        if (libro.getEditorial() == null) {
            throw new ValidacionException("La editorial es obligatoria.");
        }
        Optional.ofNullable(libro.getPaginas())
            .filter(p -> p <= 0)
            .ifPresent(p -> { throw new ValidacionException("Las páginas deben ser un número positivo."); });
    }

    // Método utilitario funcional — convierte cadena vacía/blank en null
    private static String nullIfBlank(String s) {
        return (s == null || s.isBlank()) ? null : s.strip();
    }
}
```

### 3.7 `service/AutorService.java`

```java
@Service
@Transactional
public class AutorService {

    private final AutorRepository autorRepository;
    private final LibroRepository libroRepository;

    public AutorService(AutorRepository autorRepository, LibroRepository libroRepository) {
        this.autorRepository = autorRepository;
        this.libroRepository = libroRepository;
    }

    @Transactional(readOnly = true)
    public List<Autor> listarTodos() {
        return autorRepository.findAll(Sort.by("nombre"));
    }

    public Autor guardar(Autor autor) {
        String nombreNorm = autor.getNombre().strip();
        // Verificar nombre único (case-insensitive), excepto el propio registro
        autorRepository.findByNombreIgnoreCase(nombreNorm)
            .filter(existente -> !existente.getIdAutor().equals(autor.getIdAutor()))
            .ifPresent(dup -> { throw new EntidadDuplicadaException("Autor ya registrado: " + nombreNorm); });

        autor.setNombre(nombreNorm);
        return autorRepository.save(autor);
    }

    public void eliminar(Integer idAutor) {
        Autor autor = autorRepository.findById(idAutor)
            .orElseThrow(() -> new ValidacionException("Autor no encontrado."));

        long librosAsociados = libroRepository.countByAutor(autor);
        if (librosAsociados > 0) {
            throw new EntidadEnUsoException(
                "No se puede eliminar: el autor tiene " + librosAsociados + " libro(s) registrado(s).");
        }

        autorRepository.delete(autor);
    }
}
```

`EditorialService` tiene estructura análoga a `AutorService`.

### 3.8 `view/LibroFxController.java`

```java
@Component
public class LibroFxController implements Initializable {

    // Tabla y formulario
    @FXML private TableView<Libro> tablaLibros;
    @FXML private TableColumn<Libro, String> colTitulo, colAutor, colEditorial, colArea, colIsbn;
    @FXML private TableColumn<Libro, Boolean> colDisponible;

    // Filtros de búsqueda
    @FXML private TextField filtroTitulo, filtroAutor, filtroEditorial, filtroArea, filtroIsbn;

    // Formulario
    @FXML private TextField txtTitulo, txtIsbn, txtArea, txtPaginas, txtAnio;
    @FXML private ComboBox<Autor> cmbAutor;
    @FXML private ComboBox<Editorial> cmbEditorial;
    @FXML private Label lblEstado;

    private final LibroService libroService;
    private final AutorService autorService;
    private final EditorialService editorialService;
    private final ObservableList<Libro> librosData = FXCollections.observableArrayList();

    public LibroFxController(LibroService libroService, AutorService autorService,
                              EditorialService editorialService) {
        this.libroService = libroService;
        this.autorService = autorService;
        this.editorialService = editorialService;
    }

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        configurarColumnas();
        cargarDatos();
        configurarFiltros();
    }

    private void configurarColumnas() {
        colTitulo.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getTitulo()));
        colAutor.setCellValueFactory(data ->
            new SimpleStringProperty(data.getValue().getAutor().getNombre()));
        colEditorial.setCellValueFactory(data ->
            new SimpleStringProperty(data.getValue().getEditorial().getNombre()));
        colDisponible.setCellValueFactory(data ->
            new SimpleBooleanProperty(data.getValue().isDisponible()));
    }

    private void cargarDatos() {
        librosData.setAll(libroService.listarTodos());
        tablaLibros.setItems(librosData);
        cmbAutor.setItems(FXCollections.observableArrayList(autorService.listarTodos()));
        cmbEditorial.setItems(FXCollections.observableArrayList(editorialService.listarTodos()));
    }

    @FXML
    public void onBuscar() {
        List<Libro> resultado = libroService.buscarAvanzado(
            filtroTitulo.getText(), filtroAutor.getText(),
            filtroEditorial.getText(), filtroArea.getText(), filtroIsbn.getText()
        );
        librosData.setAll(resultado);
    }

    @FXML
    public void onLimpiarFiltros() {
        Stream.of(filtroTitulo, filtroAutor, filtroEditorial, filtroArea, filtroIsbn)
              .forEach(tf -> tf.setText(""));
        cargarDatos();
    }

    @FXML
    public void onGuardar() {
        try {
            Libro libro = obtenerLibroDelFormulario();
            libroService.guardar(libro);
            cargarDatos();
            limpiarFormulario();
            mostrarEstado("Libro guardado correctamente.", true);
        } catch (EntidadDuplicadaException | ValidacionException e) {
            mostrarEstado(e.getMessage(), false);
        }
    }

    @FXML
    public void onEliminar() {
        Optional.ofNullable(tablaLibros.getSelectionModel().getSelectedItem())
            .ifPresentOrElse(
                libro -> {
                    try {
                        libroService.eliminar(libro.getIdLibro());
                        cargarDatos();
                        mostrarEstado("Libro eliminado.", true);
                    } catch (EntidadEnUsoException e) {
                        mostrarEstado(e.getMessage(), false);
                    }
                },
                () -> mostrarEstado("Seleccione un libro de la tabla.", false)
            );
    }

    private void mostrarEstado(String msg, boolean exito) {
        lblEstado.setText(msg);
        lblEstado.getStyleClass().setAll(exito ? "label-success" : "label-error");
    }
}
```

### 3.9 FXML — `libro_panel.fxml` (estructura)

```
BorderPane
├── top:   HBox — filtros de búsqueda (5 TextField + botón Buscar + botón Limpiar)
├── center: SplitPane horizontal (ratio 60/40)
│   ├── left:  TableView (tabla de libros con columnas)
│   └── right: ScrollPane > VBox (formulario: título, autor ComboBox, editorial ComboBox,
│                                   isbn, área, páginas, año + botones Guardar/Limpiar)
└── bottom: Label lblEstado (mensajes de éxito/error)
```

---

## 4. Patrones Funcionales (Java 21)

| Patrón | Dónde se aplica |
|---|---|
| `Optional<T>` | `findByIsbn`, retorno de búsquedas en repo, `onEliminar()` con selection |
| `ifPresentOrElse` | `onEliminar()` — bifurcación sin if/else |
| `ifPresent + throw` | Validación de duplicados en `guardar()` |
| `filter` en Optional | Filtrar el propio registro al validar duplicados en edición |
| `Stream.of().forEach` | `onLimpiarFiltros()` — limpiar todos los TextField en una línea |
| `nullIfBlank` | Conversión funcional de vacío → null para filtros JPQL opcionales |
| JPQL con parámetros opcionales | `IS NULL OR LIKE` — query funcional con filtros combinables |

---

## 5. Escalabilidad y Mantenibilidad

- **Agregar 6to filtro**: añadir parámetro a `buscarAvanzado()` en servicio y repo, y una cláusula `AND` en la query JPQL. La UI solo agrega un `TextField` más.
- **Paginación futura**: `LibroRepository` puede migrar a `findAll(Pageable)` sin cambiar la firma del servicio.
- **Caché de catálogo**: si el catálogo crece, `listarTodos()` puede decorarse con `@Cacheable("libros")` sin cambiar el controlador.
- **Auditoría**: `LibroService.guardar()` y `eliminar()` tendrán llamadas a `AuditoriaService` en Fase 9.

---

## 6. Criterios de Verificación

```
✅ Crear libro con autor y editorial existentes → aparece en tabla
✅ Crear libro con ISBN duplicado → error "ISBN ya registrado"
✅ Editar título de libro existente → cambio reflejado en tabla
✅ Eliminar libro disponible (no prestado) → desaparece de tabla
✅ Eliminar libro prestado (disponible=false) → error "está prestado"
✅ Buscar por título parcial → filtra correctamente (case-insensitive)
✅ Buscar con 3 filtros simultáneos → intersección correcta
✅ Limpiar filtros → se muestra toda la lista
✅ Crear autor duplicado → error "Autor ya registrado"
✅ Eliminar autor con libros → error con cantidad de libros asociados
✅ Eliminar autor sin libros → se elimina correctamente
✅ ComboBox autores/editoriales → se carga con datos de BD
```
