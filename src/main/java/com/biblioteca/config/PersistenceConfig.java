package com.biblioteca.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.persistence.EntityManagerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import javax.sql.DataSource;
import java.util.Properties;

/**
 * Configuración de persistencia: DataSource (HikariCP), JPA/Hibernate y transacciones.
 *
 * Las credenciales se leen primero de variables de entorno del sistema operativo
 * (DB_HOST, DB_PORT, DB_NAME, DB_USER, DB_PASSWORD) y si no están definidas,
 * se usan los valores por defecto de application.properties.
 */
@Configuration
@EnableJpaRepositories(basePackages = "com.biblioteca.repository")
@EnableTransactionManagement
public class PersistenceConfig {

    @Autowired
    private Environment env;

    @Bean
    public DataSource dataSource() {
        // Leer credenciales: variables de entorno tienen prioridad sobre application.properties
        String host     = getEnvOrProp("DB_HOST",     "db.host",     "localhost");
        String port     = getEnvOrProp("DB_PORT",     "db.port",     "5432");
        String dbName   = getEnvOrProp("DB_NAME",     "db.name",     "bd_biblioteca");
        String username = getEnvOrProp("DB_USER",     "db.username", "postgres");
        String password = getEnvOrProp("DB_PASSWORD", "db.password", "");

        String jdbcUrl = "jdbc:postgresql://" + host + ":" + port + "/" + dbName;

        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(jdbcUrl);
        config.setUsername(username);
        config.setPassword(password);
        config.setMaximumPoolSize(Integer.parseInt(
                env.getProperty("db.pool.max", "10")));
        config.setMinimumIdle(Integer.parseInt(
                env.getProperty("db.pool.min", "2")));
        config.setConnectionTimeout(Long.parseLong(
                env.getProperty("db.pool.connection-timeout", "30000")));
        config.setPoolName("BibliotecaPool");
        config.addDataSourceProperty("cachePrepStmts", "true");
        config.addDataSourceProperty("prepStmtCacheSize", "250");

        return new HikariDataSource(config);
    }

    @Bean
    public LocalContainerEntityManagerFactoryBean entityManagerFactory(DataSource dataSource) {
        LocalContainerEntityManagerFactoryBean emf = new LocalContainerEntityManagerFactoryBean();
        emf.setDataSource(dataSource);
        emf.setPackagesToScan("com.biblioteca.model");

        HibernateJpaVendorAdapter vendorAdapter = new HibernateJpaVendorAdapter();
        vendorAdapter.setShowSql(false);
        emf.setJpaVendorAdapter(vendorAdapter);

        Properties hibernateProps = new Properties();
        hibernateProps.setProperty("hibernate.hbm2ddl.auto",
                env.getProperty("hibernate.ddl-auto", "validate"));
        hibernateProps.setProperty("hibernate.show_sql",
                env.getProperty("hibernate.show_sql", "false"));
        hibernateProps.setProperty("hibernate.format_sql",
                env.getProperty("hibernate.format_sql", "true"));
        hibernateProps.setProperty("hibernate.dialect",
                "org.hibernate.dialect.PostgreSQLDialect");
        hibernateProps.setProperty("hibernate.globally_quoted_identifiers", "false");

        emf.setJpaProperties(hibernateProps);
        return emf;
    }

    @Bean
    public JpaTransactionManager transactionManager(EntityManagerFactory entityManagerFactory) {
        return new JpaTransactionManager(entityManagerFactory);
    }

    /**
     * Lee un valor primero de variable de entorno del OS, luego de application.properties,
     * y si no existe en ninguno, usa el valor por defecto.
     */
    private String getEnvOrProp(String envVar, String propKey, String defaultValue) {
        String envValue = System.getenv(envVar);
        if (envValue != null && !envValue.isBlank()) {
            return envValue;
        }
        return env.getProperty(propKey, defaultValue);
    }
}
