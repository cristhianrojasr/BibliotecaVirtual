package com.biblioteca.config;

import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.PropertySource;

/**
 * Configuración raíz de Spring.
 * Activa el escaneo de componentes y carga la configuración de persistencia.
 */
@Configuration
@ComponentScan(basePackages = "com.biblioteca")
@PropertySource("classpath:application.properties")
@Import(PersistenceConfig.class)
public class AppConfig {
}
