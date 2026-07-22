@echo off
REM ============================================================
REM Sistema Bibliotecario NUSEFA — Script de arranque
REM Configura las credenciales de base de datos y lanza la app
REM ============================================================

REM Configurar credenciales de base de datos
REM Modificar estos valores segun el entorno de instalacion
set DB_HOST=localhost
set DB_PORT=5432
set DB_NAME=bd_biblioteca
set DB_USER=postgres
set DB_PASSWORD=123456

REM Lanzar la aplicacion
java --module-path javafx-sdk\lib ^
     --add-modules javafx.controls,javafx.fxml,javafx.graphics ^
     -jar target\biblioteca-app.jar

pause
