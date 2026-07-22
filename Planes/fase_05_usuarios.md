# Fase 5 — Gestión de Usuarios del Sistema

> **Estado**: ⬜ Pendiente  
> **Depende de**: Fase 3 (shell Admin) + Fase 2 (SesionUsuario disponible)  
> **Objetivo**: CRUD completo de usuarios del sistema con protecciones críticas de integridad: no desactivar al usuario en sesión activa, no desactivar al último Administrador activo, y nunca hacer DELETE físico (soft delete con `activo=false`). Solo accesible para ADMINISTRADOR.

---

## 1. Archivos a Crear

```
src/main/java/com/biblioteca/
├── service/
│   └── UsuarioAdminService.java         CRUD usuarios + protecciones de integridad
└── view/
    ├── UsuarioAdminFxController.java    controlador FXML del panel de usuarios
    └── CambiarPasswordDialog.java       diálogo modal para cambio de contraseña

src/main/resources/fxml/
    └── usuario_admin_panel.fxml         tabla + formulario + botón cambio password
```

> **Nota**: `UsuarioRepository.java` fue creado en Fase 2 — ya incluye `countByTipoUsuarioAndActivoTrue()` necesario aquí.

---

## 2. Principios SOLID Aplicados

### SRP — Single Responsibility Principle
- `UsuarioAdminService`: gestiona el **ciclo de vida** de usuarios del sistema (crear, editar, desactivar, cambiar password). **No** autentica — eso sigue siendo `AutenticacionService`.
- `CambiarPasswordDialog`: gestiona **únicamente** la UI del cambio de contraseña. No tiene lógica de negocio.

### OCP — Open/Closed Principle
- Las reglas de integridad (no desactivar último admin, no desactivar usuario en sesión) se implementan como **predicados** componibles — agregar una nueva regla es añadir un `Predicate<Usuario>` sin modificar los existentes.

### DIP — Dependency Inversion Principle
- `UsuarioAdminService` recibe `UsuarioRepository`, `PasswordHasher` y `SesionUsuario` por constructor.
- `UsuarioAdminFxController` recibe `UsuarioAdminService` — nunca accede al repositorio directamente.

### ISP — Interface Segregation Principle
- La interfaz pública de `UsuarioAdminService` es pequeña y específica (5 métodos). El Prestamista nunca tiene acceso a este servicio — no existe una interfaz compartida con operaciones innecesarias para ese rol.

---

## 3. Detalle de Implementación

### 3.1 `service/UsuarioAdminService.java`

```java
@Service
@Transactional
public class UsuarioAdminService {

    private final UsuarioRepository usuarioRepository;
    private final PasswordHasher passwordHasher;
    private final SesionUsuario sesionUsuario;

    // Predicados de protección — OCP: agregar regla = agregar Predicate
    private final Predicate<Usuario> esUsuarioActual =
        u -> sesionUsuario.getUsuarioActual()
                          .map(actual -> actual.getIdUsuario().equals(u.getIdUsuario()))
                          .orElse(false);

    private final Predicate<Usuario> esUltimoAdminActivo = u ->
        u.getTipoUsuario() == Rol.ADMINISTRADOR
        && usuarioRepository.countByTipoUsuarioAndActivoTrue(Rol.ADMINISTRADOR) <= 1;

    public UsuarioAdminService(UsuarioRepository usuarioRepository,
                                PasswordHasher passwordHasher,
                                SesionUsuario sesionUsuario) {
        this.usuarioRepository = usuarioRepository;
        this.passwordHasher = passwordHasher;
        this.sesionUsuario = sesionUsuario;
    }

    @Transactional(readOnly = true)
    public List<Usuario> listarTodos() {
        return usuarioRepository.findAll(Sort.by("username"));
    }

    /**
     * Crea un nuevo usuario. Hashea la contraseña antes de persistir.
     * @throws EntidadDuplicadaException si el username ya existe
     */
    public Usuario crearUsuario(String username, String passwordPlano, Rol rol, String nombreCompleto) {
        if (usuarioRepository.existsByUsernameIgnoreCase(username)) {
            throw new EntidadDuplicadaException("El nombre de usuario '" + username + "' ya está en uso.");
        }
        Usuario nuevo = new Usuario();
        nuevo.setUsername(username.strip().toLowerCase());
        nuevo.setPasswordHash(passwordHasher.hashear(passwordPlano));
        nuevo.setTipoUsuario(rol);
        nuevo.setNombreCompleto(nombreCompleto);
        nuevo.setActivo(true);
        return usuarioRepository.save(nuevo);
    }

    /**
     * Edita datos no sensibles (nombre completo, rol).
     * Para cambiar password, usar cambiarPassword().
     */
    public Usuario editarUsuario(Integer idUsuario, String nuevoNombreCompleto, Rol nuevoRol) {
        Usuario usuario = findOrThrow(idUsuario);
        usuario.setNombreCompleto(nuevoNombreCompleto);
        usuario.setTipoUsuario(nuevoRol);
        return usuarioRepository.save(usuario);
    }

    /**
     * Soft delete — cambia activo a false/true.
     * @throws ValidacionException si viola las reglas de integridad
     */
    public void cambiarEstado(Integer idUsuario, boolean nuevoEstado) {
        Usuario usuario = findOrThrow(idUsuario);

        // Solo validar al desactivar (nuevoEstado = false)
        if (!nuevoEstado) {
            validarQueSePuedeDesactivar(usuario);
        }

        usuario.setActivo(nuevoEstado);
        usuarioRepository.save(usuario);
    }

    /**
     * Cambia la contraseña de un usuario.
     * El admin puede cambiar la de cualquiera; el usuario puede cambiar la propia.
     */
    public void cambiarPassword(Integer idUsuario, String nuevaPasswordPlana) {
        if (nuevaPasswordPlana == null || nuevaPasswordPlana.length() < 8) {
            throw new ValidacionException("La contraseña debe tener al menos 8 caracteres.");
        }
        Usuario usuario = findOrThrow(idUsuario);
        usuario.setPasswordHash(passwordHasher.hashear(nuevaPasswordPlana));
        usuarioRepository.save(usuario);
    }

    // ---- Métodos privados ----

    private void validarQueSePuedeDesactivar(Usuario usuario) {
        if (esUsuarioActual.test(usuario)) {
            throw new ValidacionException("No puede desactivar su propio usuario mientras tiene la sesión activa.");
        }
        if (esUltimoAdminActivo.test(usuario)) {
            throw new ValidacionException("No se puede desactivar al único Administrador activo del sistema.");
        }
    }

    private Usuario findOrThrow(Integer idUsuario) {
        return usuarioRepository.findById(idUsuario)
            .orElseThrow(() -> new ValidacionException("Usuario no encontrado: " + idUsuario));
    }
}
```

### 3.2 `view/UsuarioAdminFxController.java`

```java
@Component
public class UsuarioAdminFxController implements Initializable {

    @FXML private TableView<Usuario> tablaUsuarios;
    @FXML private TableColumn<Usuario, String> colUsername, colNombreCompleto, colRol;
    @FXML private TableColumn<Usuario, Boolean> colActivo;

    @FXML private TextField txtUsername, txtNombreCompleto;
    @FXML private ComboBox<Rol> cmbRol;
    @FXML private PasswordField txtPassword;
    @FXML private Button btnGuardar, btnDesactivar, btnActivar, btnCambiarPassword;
    @FXML private Label lblEstado;

    private final UsuarioAdminService usuarioAdminService;
    private final SesionUsuario sesionUsuario;
    private final ObservableList<Usuario> usuariosData = FXCollections.observableArrayList();

    public UsuarioAdminFxController(UsuarioAdminService usuarioAdminService,
                                     SesionUsuario sesionUsuario) {
        this.usuarioAdminService = usuarioAdminService;
        this.sesionUsuario = sesionUsuario;
    }

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        configurarColumnas();
        cmbRol.setItems(FXCollections.observableArrayList(Rol.values()));
        cargarDatos();
        configurarSeleccionTabla();
    }

    private void configurarSeleccionTabla() {
        tablaUsuarios.getSelectionModel().selectedItemProperty().addListener(
            (obs, anterior, seleccionado) -> {
                boolean haySeleccion = seleccionado != null;
                btnDesactivar.setDisable(!haySeleccion);
                btnActivar.setDisable(!haySeleccion);
                btnCambiarPassword.setDisable(!haySeleccion);

                // Deshabilitar desactivar si es el usuario actual o el único admin
                Optional.ofNullable(seleccionado).ifPresent(u -> {
                    boolean esActual = sesionUsuario.getUsuarioActual()
                        .map(a -> a.getIdUsuario().equals(u.getIdUsuario()))
                        .orElse(false);
                    btnDesactivar.setDisable(!u.isActivo() || esActual);
                    btnActivar.setDisable(u.isActivo());
                });
            }
        );
    }

    @FXML
    public void onCrear() {
        try {
            usuarioAdminService.crearUsuario(
                txtUsername.getText(),
                txtPassword.getText(),
                cmbRol.getValue(),
                txtNombreCompleto.getText()
            );
            cargarDatos();
            limpiarFormulario();
            mostrarEstado("Usuario creado correctamente.", true);
        } catch (EntidadDuplicadaException | ValidacionException e) {
            mostrarEstado(e.getMessage(), false);
        }
    }

    @FXML
    public void onDesactivar() {
        ejecutarCambioEstado(false, "Usuario desactivado.");
    }

    @FXML
    public void onActivar() {
        ejecutarCambioEstado(true, "Usuario activado.");
    }

    private void ejecutarCambioEstado(boolean nuevoEstado, String mensajeExito) {
        Optional.ofNullable(tablaUsuarios.getSelectionModel().getSelectedItem())
            .ifPresentOrElse(
                u -> {
                    try {
                        usuarioAdminService.cambiarEstado(u.getIdUsuario(), nuevoEstado);
                        cargarDatos();
                        mostrarEstado(mensajeExito, true);
                    } catch (ValidacionException e) {
                        mostrarEstado(e.getMessage(), false);
                    }
                },
                () -> mostrarEstado("Seleccione un usuario.", false)
            );
    }

    private void cargarDatos() {
        usuariosData.setAll(usuarioAdminService.listarTodos());
        tablaUsuarios.setItems(usuariosData);
    }

    private void mostrarEstado(String msg, boolean exito) {
        lblEstado.setText(msg);
        lblEstado.getStyleClass().setAll(exito ? "label-success" : "label-error");
    }
}
```

### 3.3 FXML — `usuario_admin_panel.fxml` (estructura)

```
BorderPane
├── top:    HBox — título "Gestión de Usuarios del Sistema"
├── center: SplitPane horizontal (60/40)
│   ├── left:  TableView (username, nombre completo, rol, activo)
│   └── right: VBox — formulario
│              TextField: username, nombre completo
│              ComboBox: rol (ADMINISTRADOR / PRESTAMISTA)
│              PasswordField: contraseña (solo para nuevo usuario)
│              Botones: Crear | Desactivar | Activar | Cambiar Contraseña
└── bottom: Label lblEstado
```

---

## 4. Patrones Funcionales (Java 21)

| Patrón | Dónde se aplica |
|---|---|
| `Predicate<T>` | `esUsuarioActual`, `esUltimoAdminActivo` — reglas de negocio componibles |
| `Predicate` composición | Pueden combinarse con `.and()` si se agregan más reglas en el futuro |
| `Optional.map().orElse()` | Verificar si el usuario seleccionado es el de la sesión activa |
| `ifPresentOrElse` | `onDesactivar()`, `onActivar()` — acción o mensaje de error |
| `orElseThrow` | `findOrThrow()` — falla rápido con excepción descriptiva |
| `Stream` + `Sort` | `listarTodos()` ordenado por username |

---

## 5. Escalabilidad y Mantenibilidad

- **Agregar nueva regla de protección** (ej: no desactivar usuarios con préstamos activos): añadir `Predicate<Usuario> tienePrestamoActivo = ...` y encadenar con `.or()` en `validarQueSePuedeDesactivar()`. Sin modificar el resto.
- **Logs de auditoría**: `crearUsuario()`, `editarUsuario()`, `cambiarEstado()` y `cambiarPassword()` tendrán llamadas a `AuditoriaService` en Fase 9.
- **Separación de responsabilidades**: `AutenticacionService` (login) ≠ `UsuarioAdminService` (gestión). Escalar uno no afecta al otro.

---

## 6. Deudas Técnicas Relevantes

| ID | Deuda | Acción en esta fase |
|---|---|---|
| **DT-02** | Contraseñas por defecto sin expiración (`admin123`) | Registrar en UI que las contraseñas por defecto deben cambiarse. No implementar expiración automática en este ciclo. |

---

## 7. Criterios de Verificación

```
✅ Crear usuario nuevo (admin2/Admin2024!) → aparece en tabla como activo
✅ Crear usuario con username duplicado → error "nombre de usuario ya está en uso"
✅ Desactivar usuario normal → desaparece de opciones activas, tabla lo muestra inactivo
✅ Desactivar usuario de sesión activa → error "no puede desactivar su propio usuario"
✅ Desactivar el único admin activo → error "único Administrador activo"
✅ Activar usuario inactivo → estado cambia a activo
✅ Cambiar contraseña (< 8 chars) → error "al menos 8 caracteres"
✅ Cambiar contraseña válida → nuevo password funciona en login
✅ Botón Desactivar deshabilitado cuando se selecciona el usuario actual
✅ Lista ordenada alfabéticamente por username
```
