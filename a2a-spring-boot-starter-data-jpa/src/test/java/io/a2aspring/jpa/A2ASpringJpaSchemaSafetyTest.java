package io.a2aspring.jpa;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.sql.DriverManager;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.PropertySource;

class A2ASpringJpaSchemaSafetyTest {
    @Test
    void rejectsDestructiveHibernateModeBeforeItCanChangeExistingDatabaseRows() throws Exception {
        String databaseUrl = "jdbc:h2:mem:a2a-schema-safety;DB_CLOSE_DELAY=-1";
        try (var connection = DriverManager.getConnection(databaseUrl, "sa", "")) {
            connection.createStatement().execute("create table a2a_spring_task (task_id varchar(255) primary key)");
            connection.createStatement().execute("insert into a2a_spring_task values ('must-survive-startup-check')");
        }

        SpringApplication application = new SpringApplication(SchemaSafetyApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.setDefaultProperties(Map.of(
                "a2a.task-store.jpa.enabled", "true",
                "spring.jpa.hibernate.ddl-auto", "create",
                "spring.datasource.url", databaseUrl,
                "spring.datasource.username", "sa",
                "spring.datasource.password", ""));

        assertThrows(IllegalStateException.class, application::run);

        try (var connection = DriverManager.getConnection(databaseUrl, "sa", "");
                var result = connection.createStatement().executeQuery(
                        "select count(*) from a2a_spring_task where task_id = 'must-survive-startup-check'")) {
            result.next();
            assertEquals(1, result.getInt(1));
        }
    }

    @Test
    void rejectsLatePropertySourceOverridesBeforeJpaBeansInstantiate() throws Exception {
        String databaseUrl = "jdbc:h2:mem:a2a-schema-safety-late;DB_CLOSE_DELAY=-1";
        try (var connection = DriverManager.getConnection(databaseUrl, "sa", "")) {
            connection.createStatement().execute("create table a2a_spring_task (task_id varchar(255) primary key)");
            connection.createStatement().execute("insert into a2a_spring_task values ('must-survive-late-check')");
        }

        SpringApplication application = new SpringApplication(LateSchemaSafetyApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.setDefaultProperties(Map.of(
                "a2a.task-store.jpa.enabled", "true",
                "spring.jpa.hibernate.ddl-auto", "none",
                "spring.datasource.url", databaseUrl,
                "spring.datasource.username", "sa",
                "spring.datasource.password", ""));

        assertThrows(IllegalStateException.class, application::run);

        try (var connection = DriverManager.getConnection(databaseUrl, "sa", "");
                var result = connection.createStatement().executeQuery(
                        "select count(*) from a2a_spring_task where task_id = 'must-survive-late-check'")) {
            result.next();
            assertEquals(1, result.getInt(1));
        }
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    static class SchemaSafetyApplication { }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @PropertySource("classpath:unsafe-jpa.properties")
    static class LateSchemaSafetyApplication { }
}
