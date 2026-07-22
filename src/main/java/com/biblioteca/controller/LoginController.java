package com.biblioteca.controller;

import java.util.Optional;

import org.springframework.stereotype.Component;

import com.biblioteca.exception.CredencialesInvalidasException;
import com.biblioteca.exception.UsuarioInactivoException;
import com.biblioteca.model.Usuario;
import com.biblioteca.service.AutenticacionService;
import com.biblioteca.view.PrincipalViewFactory;

/**
 * Controlador Spring para el flujo de login.
 *
 * SRP: actúa como adaptador entre la vista JavaFX (LoginFxController)
 * y los servicios de negocio. No contiene lógica de autenticación
 * (eso es AutenticacionService) ni lógica de navegación (eso es PrincipalViewFactory).
 *
 * Retorna Optional<String> en lugar de lanzar excepción hacia la vista,
 * lo que permite al controlador FXML manejar el resultado de forma funcional
 * con ifPresentOrElse.
 */
@Component
public class LoginController {

    private final AutenticacionService autenticacionService;
    private final PrincipalViewFactory viewFactory;

    public LoginController(AutenticacionService autenticacionService,
                           PrincipalViewFactory viewFactory) {
        this.autenticacionService = autenticacionService;
        this.viewFactory          = viewFactory;
    }

    /**
     * Intenta autenticar y navegar a la vista del rol correspondiente.
     *
     * @param username nombre de usuario
     * @param password contraseña en texto plano
     * @return Optional.empty() si el login fue exitoso y se navegó;
     *         Optional con el mensaje de error si falló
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
