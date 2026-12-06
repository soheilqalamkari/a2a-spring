package io.a2aspring.jpa;

import org.junit.jupiter.api.Tag;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Runs the task-store server contract against the pinned MySQL LTS image. */
@Testcontainers
@Tag("mysql")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class A2ASpringJpaMySqlServerContractTest extends A2ASpringJpaServerContractTest {
    @Container
    static final MySQLContainer<?> DATABASE = new MySQLContainer<>(
            System.getProperty("a2a.test.mysql.image", "mysql:8.4.7"));

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", DATABASE::getJdbcUrl);
        registry.add("spring.datasource.username", DATABASE::getUsername);
        registry.add("spring.datasource.password", DATABASE::getPassword);
        registry.add("spring.sql.init.schema-locations", () -> "classpath:db/mysql/a2a-task-schema.sql");
    }
}
