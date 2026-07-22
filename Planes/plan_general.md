# Plan General — Sistema Bibliotecario NUSEFA

> **Última actualización**: 2026-07-21  
> **Proyecto**: `D:\SistemaBibliotecario\`  
> `groupId`: `com.biblioteca` | `artifactId`: `biblioteca-app`

---

## Panorama General

Aplicación de escritorio Java moderna para gestión bibliotecaria de producción.  
Reemplaza completamente el proyecto `PBiblioteca` existente (NetBeans + Swing + JDBC manual).

---

## Stack Tecnológico

| Tecnología | Versión | Rol |
|---|---|---|
| Java | 21 LTS | Lenguaje base |
| JavaFX + FXML | 21 | Interfaz gráfica de escritorio |
| Spring Core | 6.1.13 | Inyección de dependencias |
| Spring Data JPA | 3.3.4 | Repositorios (sin SQL manual) |
| Hibernate ORM | 6.5.2.Final | Implementación JPA |
| HikariCP | 5.1.0 | Pool de conexiones |
| PostgreSQL | 18 | Base de datos local on-premise |
| jBCrypt | 0.4 | Hash de contraseñas (rounds=12) |
| Logback | 1.5.8 | Logging a consola + archivo |
| JasperReports | 7.0.1 | Generación de reportes PDF |
| JUnit 5 | 5.11.0 | Tests unitarios |
| Mockito | 5.12.0 | Mocking para tests |
| Maven | 3.9.9 | Build y gestión de dependencias |

---

## Roles del Sistema

| Rol | Acceso |
|---|---|
| **ADMINISTRADOR** | Libros, Autores, Editoriales, Usuarios, Lectores, Dashboard, Auditoría, Reportes |
| **PRESTAMISTA** | Préstamos, Devoluciones, Lectores, Historial por DNI, Reportes |

> **Nota importante**: El **Lector** (persona física que toma libros prestados) **NO tiene cuenta de acceso al sistema**.  
> Es solo un registro en la tabla `lector`. El Prestamista consulta su historial buscando por DNI.

---

## Funcionalidades Nuevas (vs proyecto original)

- Búsqueda avanzada de libros (título, autor, editorial, área, ISBN) — todos los filtros combinables
- Historial completo de préstamos por lector (búsqueda por DNI)
- Dashboard con estadísticas (libros más prestados, lectores activos, préstamos por mes)
- Auditoría de acciones (quién hizo qué y cuándo) — solo Administrador
- ISBN como campo único en libro
- Control de multas: **NO incluido** en este plan (decisión explícita)

---

## Mejoras de Seguridad (vs proyecto original)

| Aspecto | PBiblioteca (legado) | SistemaBibliotecario (nuevo) |
|---|---|---|
| SQL Injection | ❌ SQL concatenado en 100% de consultas | ✅ JPA/Hibernate con parámetros tipados |
| Passwords | ❌ Texto plano en BD | ✅ BCrypt rounds=12 |
| Credenciales BD | ❌ `root` / `""` hardcodeadas en `Conexion.java` | ✅ Variables de entorno (`DB_HOST`, `DB_USER`, etc.) |
| Transacciones | ❌ Dos conexiones separadas sin transacción | ✅ `@Transactional` atómico (rollback automático) |
| Estado de sesión | ❌ `public static String user` (antipatrón) | ✅ `SesionUsuario` @Component singleton |
| Validación de roles | ❌ Solo en UI | ✅ Validación en capa de servicio |

---

## Fases de Implementación

| # | Fase | Estado |
|---|---|---|
| 1 | **Fundación**: Maven, PostgreSQL, Spring config base | ✅ COMPLETADA |
| 2 | **Autenticación**: Login, BCrypt, sesión, enrutamiento por rol | ⬜ Pendiente |
| 3 | **Shell de ventanas**: navegación por rol con paneles dinámicos | ⬜ Pendiente |
| 4 | **Catálogo de libros**: CRUD + búsqueda avanzada (5 filtros) | ⬜ Pendiente |
| 5 | **Gestión de usuarios del sistema**: CRUD + protecciones de integridad | ⬜ Pendiente |
| 6 | **Gestión de lectores**: CRUD + validación DNI + integración historial | ⬜ Pendiente |
| 7 | **Préstamos y devoluciones**: transacciones atómicas (corrige bug crítico) | ⬜ Pendiente |
| 8 | **Historial de préstamos**: por lector/DNI + filtros estado/fecha | ⬜ Pendiente |
| 9 | **Auditoría de acciones**: registro inmutable + solo Admin | ⬜ Pendiente |
| 10 | **Dashboard con estadísticas**: métricas + JavaFX Charts | ⬜ Pendiente |
| 11 | **Reportes con JasperReports**: PDF exportados al Desktop | ⬜ Pendiente |
| 12 | **Pruebas, empaquetado y despliegue**: JUnit + fat JAR + migración de datos | ⬜ Pendiente |

> Ver los archivos `fase_0N_*.md` en esta misma carpeta para el plan detallado de cada fase.

---

## Fuera del Scope (decisión explícita)

- ❌ Control de multas por atraso
- ❌ Login de lectores como usuarios del sistema
- ❌ Notificaciones de vencimiento
- ❌ Reservas de libros
