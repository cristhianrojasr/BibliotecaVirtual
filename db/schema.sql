-- ============================================================
-- ESQUEMA BASE DE DATOS â€” SISTEMA BIBLIOTECARIO NUSEFA
-- Motor: PostgreSQL
-- ============================================================

-- Limpiar si existe (orden inverso de dependencias)
DROP TABLE IF EXISTS auditoria CASCADE;
DROP TABLE IF EXISTS prestamo CASCADE;
DROP TABLE IF EXISTS libro CASCADE;
DROP TABLE IF EXISTS editorial CASCADE;
DROP TABLE IF EXISTS autor CASCADE;
DROP TABLE IF EXISTS lector CASCADE;
DROP TABLE IF EXISTS usuario CASCADE;

-- ------------------------------------------------------------
-- USUARIO (cuentas de acceso al sistema)
-- ------------------------------------------------------------
CREATE TABLE usuario (
    id_usuario     SERIAL PRIMARY KEY,
    nombre         VARCHAR(100) NOT NULL,
    apellido       VARCHAR(100) NOT NULL,
    username       VARCHAR(50)  NOT NULL UNIQUE,
    password_hash  VARCHAR(255) NOT NULL,
    tipo_usuario   VARCHAR(20)  NOT NULL,                -- 'ADMINISTRADOR' | 'PRESTAMISTA'
    celular        VARCHAR(20),
    activo         BOOLEAN      NOT NULL DEFAULT TRUE,
    fecha_creacion TIMESTAMP    NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_tipo_usuario CHECK (tipo_usuario IN ('ADMINISTRADOR', 'PRESTAMISTA'))
);

-- ------------------------------------------------------------
-- LECTOR (personas que toman libros â€” NO son usuarios del sistema)
-- ------------------------------------------------------------
CREATE TABLE lector (
    id_lector     SERIAL PRIMARY KEY,
    nombre        VARCHAR(100) NOT NULL,
    apellido      VARCHAR(100) NOT NULL,
    direccion     VARCHAR(150),
    dni           VARCHAR(20)  NOT NULL UNIQUE,
    celular       VARCHAR(20),
    correo        VARCHAR(100),
    fecha_ingreso DATE         NOT NULL,
    activo        BOOLEAN      NOT NULL DEFAULT TRUE
);

-- ------------------------------------------------------------
-- AUTOR
-- ------------------------------------------------------------
CREATE TABLE autor (
    id_autor SERIAL PRIMARY KEY,
    nombre   VARCHAR(150) NOT NULL UNIQUE
);

-- ------------------------------------------------------------
-- EDITORIAL
-- ------------------------------------------------------------
CREATE TABLE editorial (
    id_editorial SERIAL PRIMARY KEY,
    nombre       VARCHAR(150) NOT NULL UNIQUE
);

-- ------------------------------------------------------------
-- LIBRO
-- ------------------------------------------------------------
CREATE TABLE libro (
    id_libro      SERIAL PRIMARY KEY,
    isbn          VARCHAR(20)  UNIQUE,
    titulo        VARCHAR(200) NOT NULL,
    subtitulo     VARCHAR(200),
    id_autor      INT          NOT NULL REFERENCES autor(id_autor),
    fecha_edicion DATE,
    area          VARCHAR(100),
    id_editorial  INT          NOT NULL REFERENCES editorial(id_editorial),
    edicion       VARCHAR(50),
    idioma        VARCHAR(50),
    paginas       INT,
    disponible    BOOLEAN      NOT NULL DEFAULT TRUE
);

-- ------------------------------------------------------------
-- PRESTAMO
-- ------------------------------------------------------------
CREATE TABLE prestamo (
    id_prestamo              SERIAL PRIMARY KEY,
    id_lector                INT          NOT NULL REFERENCES lector(id_lector),
    id_libro                 INT          NOT NULL REFERENCES libro(id_libro),
    fecha_prestamo           TIMESTAMP    NOT NULL DEFAULT NOW(),
    fecha_devolucion_estimada DATE        NOT NULL,
    fecha_devolucion_real    DATE,
    descripcion              VARCHAR(255),
    estado                   VARCHAR(20)  NOT NULL DEFAULT 'ACTIVO'
    -- estado: 'ACTIVO' | 'DEVUELTO'
);

-- ------------------------------------------------------------
-- AUDITORÃA
-- ------------------------------------------------------------
CREATE TABLE auditoria (
    id_auditoria     SERIAL PRIMARY KEY,
    id_usuario       INT          REFERENCES usuario(id_usuario),  -- nullable (login fallido)
    username         VARCHAR(50)  NOT NULL,
    accion           VARCHAR(100) NOT NULL,
    descripcion      TEXT,
    entidad_afectada VARCHAR(50),
    id_entidad       INT,
    fecha_hora       TIMESTAMP    NOT NULL DEFAULT NOW()
);

-- ============================================================
-- DATOS INICIALES
-- Los usuarios admin/prestamista los crea DataInitializer.java
-- al primer arranque con hashes BCrypt correctos.
-- ============================================================