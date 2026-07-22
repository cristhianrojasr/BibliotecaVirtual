# Fase 2 — Autenticación, Sesión y Enrutamiento por Rol

> **Estado**: ⬜ Pendiente  
> **Depende de**: Fase 1 (completada)  
> **Objetivo**: Login funcional con BCrypt, sesión singleton gestionada por Spring, y enrutamiento automático a la vista correspondiente según el rol del usuario autenticado.

---

## 1. Archivos a Crear

```
src/main/java/com/biblioteca/
├── model/
│   ├── Rol.java                           enum JPA: ADMINISTRADOR, PRESTAMISTA
│   └── Usuario.java                       @Entity tabla usuario
├── session/
│   └── SesionUsuario.java                 @Component singleton — estado de sesión activa
├── repository/
│   └── UsuarioRepository.java             findByUsername (retorna Optional<Usuario>)
├── service/
│   └── AutenticacionService.java          autenticar() con BCrypt + auditoría post-login
├── exception/
│   ├── CredencialesInvalidasException.java  runtime exception, mensaje genérico
│   └── UsuarioInactivoException.java        runtime exception, usuario desactivado
├── controller/
│   └── LoginController.java               @Component Spring — adapta vista → servicio
├── view/
│   ├── LoginView.java                     @Component — carga y muestra login.fxml
│   ├── LoginFxController.java             controlador FXML (NO bean Spring)
│   ├── PrincipalViewFactory.java          @Component — Map<Rol,Runnable> enrutamiento
│   ├── BAdministradorView.java            @Component stub (Fase 3 implementa el shell completo)
│   └── BPrestamistaView.java             @Component stub (Fase 3 implementa el shell completo)
└── view/fxml/
    └── login.fxml                         UI del formulario de login — dark theme
```

---

## 2. Principios SOLID Aplicados

### SRP — Single Responsibility Principle
- `AutenticacionService`: **solo** valida credenciales y lanza excepciones tipadas. No gestiona sesión ni navega vistas.
- `SesionUsuario`: **solo** almacena y expone el estado del usuario activo. No autentica ni navega.
- `LoginController`: **solo** hace de adaptador entre `LoginFxController` y `AutenticacionService`. No tiene lógica de negocio propia.
- `PrincipalViewFactory`: **solo** enruta a la vista correcta según rol. No sabe nada de autenticación.

### OCP — Open/Closed Principle
- `PrincipalViewFactory` usa `Map<Rol, Runnable>` — agregar un nuevo rol en el futuro requiere **solo una nueva entrada en el Map**, sin modificar código existente.

```java
// CERRADO a modificación, ABIERTO a extensión:
Map<Rol, Runnable> rutas = Map.of(
    Rol.ADMINISTRADOR, adminView::mostrar,
    Rol.PRESTAMISTA,   prestamistaView::mostrar
);
```

### DIP — Dependency Inversion Principle
- `AutenticacionService` recibe `UsuarioRepository` (interfaz Spring Data) por constructor — nunca depende de la implementación concreta de Hibernate.
- Constructor injection obligatorio sobre `@Autowired` en campo — facilita tests sin Spring context.

### ISP — Interface Segregation Principle
- `AutenticacionService` no expone métodos de administración de usuarios (esos van en `UsuarioAdminService`, Fase 5). El Prestamista nunca recibirá métodos que no le corresponden.

---

## 3. Detalle de Implementación

### 3.1 `model/Rol.java`

```java
public enum Rol {
    ADMINISTRADOR,
    PRESTAMISTA
}
```

### 3.2 `model/Usuario.java`

```java
@Entity
@Table(name = "usuario")
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_usuario")
    private Integer idUsuario;

    @Column(name = "username", nullable = false, unique = true, length = 50)
    private String username;

    @Column(name = "password_hash", nullable = false, length = 60)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_usuario", nullable = false, length = 20)
    private Rol tipoUsuario;

    @Column(name = "activo", nullable = false)
    private boolean activo;

    @Column(name = "nombre_completo", length = 100)
    private String nombreCompleto;

    // Getters sin setters en campos de identidad — inmutabilidad parcial
    // Constructor protegido para JPA, constructor público con todos los campos
}
```

### 3.3 `session/SesionUsuario.java`

```java
@Component
public class SesionUsuario {

    private Usuario usuarioActual;   // null = sin sesión activa

    public void iniciarSesion(Usuario usuario) {
        this.usuarioActual = Objects.requireNonNull(usuario);
    }

    public void cerrarSesion() {
        this.usuarioActual = null;
    }

    public Optional<Usuario> getUsuarioActual() {
        return Optional.ofNullable(usuarioActual);
    }

    public boolean haySesionActiva() {
        return usuarioActual != null;
    }

    // Conveniente para auditoría — no lanza excepción si no hay sesión
    public String getUsernameActual() {
        return getUsuarioActual()
                .map(Usuario::getUsername)
                .orElse("SISTEMA");
    }
}
```

### 3.4 `repository/UsuarioRepository.java`

```java
public interface UsuarioRepository extends JpaRepository<Usuario, Integer> {

    // Optional — nunca retorna null; el caller decide qué hacer si no existe
    Optional<Usuario> findByUsername(String username);

    // Útil para validaciones en UsuarioAdminService (Fase 5)
    boolean existsByUsernameIgnoreCase(String username);

    // Cantidad de admins activos — crítico para no desactivar el último (Fase 5)
    long countByTipoUsuarioAndActivoTrue(Rol tipoUsuario);
}
```

### 3.5 `service/AutenticacionService.java`

```java
@Service
public class AutenticacionService {

    private final UsuarioRepository usuarioRepository;
    private final SesionUsuario sesionUsuario;
    private final PasswordHasher passwordHasher;

    // Constructor injection — testeable sin Spring
    public AutenticacionService(UsuarioRepository usuarioRepository,
                                 SesionUsuario sesionUsuario,
                                 PasswordHasher passwordHasher) {
        this.usuarioRepository = usuarioRepository;
        this.sesionUsuario = sesionUsuario;
        this.passwordHasher = passwordHasher;
    }

    /**
     * Autentica al usuario. Lanza excepción tipada en caso de fallo.
     * Mensaje de error SIEMPRE genérico para no revelar si el usuario existe.
     *
     * @throws CredencialesInvalidasException si usuario no existe o password incorrecto
     * @throws UsuarioInactivoException       si usuario existe pero está desactivado
     */
    @Transactional(readOnly = true)
    public Usuario autenticar(String username, String passwordPlano) {
        Usuario usuario = usuarioRepository.findByUsername(username)
                .orElseThrow(CredencialesInvalidasException::new);

        if (!usuario.isActivo()) {
            throw new UsuarioInactivoException(username);
        }

        if (!passwordHasher.verificar(passwordPlano, usuario.getPasswordHash())) {
            throw new CredencialesInvalidasException();
        }

        sesionUsuario.iniciarSesion(usuario);
        return usuario;
    }
}
```

### 3.6 Excepciones

```java
// Mensaje genérico — NO revela si el usuario existe (OWASP A07)
public class CredencialesInvalidasException extends RuntimeException {
    public CredencialesInvalidasException() {
        super("Credenciales inválidas. Verifique usuario y contraseña.");
    }
}

public class UsuarioInactivoException extends RuntimeException {
    public UsuarioInactivoException(String username) {
        super("El usuario '" + username + "' está desactivado. Contacte al administrador.");
    }
}
```

### 3.7 `controller/LoginController.java`

```java
@Component
public class LoginController {

    private final AutenticacionService autenticacionService;
    private final PrincipalViewFactory viewFactory;

    public LoginController(AutenticacionService autenticacionService,
                           PrincipalViewFactory viewFactory) {
        this.autenticacionService = autenticacionService;
        this.viewFactory = viewFactory;
    }

    /**
     * Retorna Optional vacío si login exitoso (y navega a la vista del rol).
     * Retorna Optional con el mensaje de error si falla.
     */
    public Optional<String> login(String username, String password) {
        try {
            Usuario usuario = autenticacionService.autenticar(username, password);
            viewFactory.navegarSegunRol(usuario.getTipoUsuario());
            return Optional.empty();
        } catch (UsuarioInactivoException | CredencialesInvalidasException e) {
            return Optional.of(e.getMessage());
        }
    }
}
```

### 3.8 `view/PrincipalViewFactory.java`

```java
@Component
public class PrincipalViewFactory {

    private final BAdministradorView adminView;
    private final BPrestamistaView prestamistaView;
    private final Map<Rol, Runnable> rutas;

    public PrincipalViewFactory(BAdministradorView adminView,
                                 BPrestamistaView prestamistaView) {
        this.adminView = adminView;
        this.prestamistaView = prestamistaView;
        // Map inmutable — OCP: no se modifica para agregar roles
        this.rutas = Map.of(
            Rol.ADMINISTRADOR, adminView::mostrar,
            Rol.PRESTAMISTA,   prestamistaView::mostrar
        );
    }

    public void navegarSegunRol(Rol rol) {
        Optional.ofNullable(rutas.get(rol))
                .orElseThrow(() -> new IllegalStateException("Rol sin vista registrada: " + rol))
                .run();
    }
}
```

### 3.9 `view/LoginView.java`

```java
@Component
public class LoginView {

    private final ApplicationContext ctx;

    public LoginView(ApplicationContext ctx) {
        this.ctx = ctx;
    }

    public void mostrar() {
        try {
            FXMLLoader loader = new FXMLLoader(
                getClass().getResource("/fxml/login.fxml"));
            // FXMLLoader resuelve controladores como beans Spring
            loader.setControllerFactory(ctx::getBean);
            Parent root = loader.load();
            Stage stage = new Stage();
            stage.setScene(new Scene(root, 500, 350));
            stage.setTitle("Sistema Bibliotecario NUSEFA — Login");
            stage.setResizable(false);
            stage.show();
        } catch (IOException e) {
            throw new RuntimeException("No se pudo cargar login.fxml", e);
        }
    }
}
```

### 3.10 `view/LoginFxController.java`

```java
// NO es bean Spring — es instanciado por FXMLLoader vía ctx::getBean
@Component
public class LoginFxController {

    @FXML private TextField txtUsername;
    @FXML private PasswordField txtPassword;
    @FXML private Label lblError;
    @FXML private Button btnLogin;

    private final LoginController loginController;

    public LoginFxController(LoginController loginController) {
        this.loginController = loginController;
    }

    @FXML
    public void onLogin() {
        String user = txtUsername.getText().strip();
        String pass = txtPassword.getText();

        if (user.isBlank() || pass.isBlank()) {
            lblError.setText("Ingrese usuario y contraseña.");
            return;
        }

        loginController.login(user, pass).ifPresentOrElse(
            error -> lblError.setText(error),          // fallo — mostrar mensaje
            () -> cerrarVentana()                       // éxito — cerrar login
        );
    }

    private void cerrarVentana() {
        btnLogin.getScene().getWindow().hide();
    }
}
```

### 3.11 `view/fxml/login.fxml` (estructura)

- `BorderPane` root, dark theme (`#1a1a2e`)
- Centro: `VBox` con logo, `TextField` usuario, `PasswordField` contraseña, `Button` Login
- `Label` de error visible solo cuando hay mensaje
- Estilo inline o referencia a `estilos.css` (Fase 3 define el CSS completo)

### 3.12 Stubs para Fase 3

```java
// BAdministradorView.java — stub mínimo para que compile
@Component
public class BAdministradorView {
    public void mostrar() {
        // TODO: Fase 3 implementa shell completo
        System.out.println("[STUB] BAdministradorView.mostrar()");
    }
}

// BPrestamistaView.java — idéntico al anterior
```

---

## 4. Patrones Funcionales (Java 21)

| Patrón | Dónde se aplica | Ejemplo |
|---|---|---|
| `Optional<T>` | `findByUsername`, retorno de `login()`, `getUsuarioActual()` | Evita NPE y fuerza al caller a manejar el caso vacío |
| `ifPresentOrElse` | `LoginFxController.onLogin()` | Bifurcación funcional sin if/else explícito |
| Method reference | `PrincipalViewFactory.rutas` | `adminView::mostrar` en lugar de lambda `() -> adminView.mostrar()` |
| `Map.of()` | `PrincipalViewFactory` | Mapa inmutable — el estado de rutas no puede mutar en runtime |
| `orElseThrow` | `autenticar()`, `navegarSegunRol()` | Falla rápido con excepción descriptiva |
| `map().orElse()` | `getUsernameActual()` | Transformación funcional de Optional |

---

## 5. Escalabilidad y Mantenibilidad

- **Agregar nuevo rol** (ej: DIRECTOR): crear `BDirectorView`, agregar 1 entrada en `PrincipalViewFactory.rutas`. Cero cambios en el resto del código.
- **Cambiar algoritmo de hashing**: solo modificar `PasswordHasher` (ya abstraída en Fase 1). `AutenticacionService` no cambia.
- **Logging de intentos de login**: agregar llamada a `AuditoriaService` en `AutenticacionService.autenticar()` — ver Fase 9 para la integración completa.
- **Timeout de sesión**: `SesionUsuario` puede extenderse con `Instant ultimaActividad` sin romper contratos actuales.

---

## 6. Deudas Técnicas Relevantes

| ID | Deuda | Acción en esta fase |
|---|---|---|
| **DT-01** | `db.password=123456` en `application.properties` | Documentar; se resuelve en Fase 12 con variables de entorno en `run.bat` |
| **DT-02** | Contraseñas por defecto sin expiración (`admin123`) | No implementar ahora; registrar como requisito futuro |
| **DT-05** | Sin timeout de sesión | `SesionUsuario` incluirá campo `ultimaActividad` en stub para facilitar la futura implementación |

---

## 7. Criterios de Verificación

```
✅ admin/admin123        → BAdministradorView.mostrar() llamado (ver consola)
✅ prestamista/prestamista123 → BPrestamistaView.mostrar() llamado (ver consola)
✅ usuario inexistente   → mensaje genérico "Credenciales inválidas..." (NO "usuario no encontrado")
✅ password incorrecto   → mismo mensaje genérico (NO "contraseña incorrecta")
✅ usuario activo=false  → mensaje "usuario desactivado"
✅ campos vacíos         → validación en UI, NO llega al servicio
✅ SesionUsuario.getUsuarioActual() retorna Optional presente después del login exitoso
✅ mvn compile           → BUILD SUCCESS sin errores
```
