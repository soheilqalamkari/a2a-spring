package io.a2aspring.jpa;

import org.junit.jupiter.api.Tag;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.containers.OracleContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Runs the task-store server contract against the pinned Oracle XE image. */
@Testcontainers
@Tag("oracle")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class A2ASpringJpaOracleServerContractTest extends A2ASpringJpaServerContractTest {
    @Container
    static final OracleContainer DATABASE = createDatabase();

    private static OracleContainer createDatabase() {
        OracleContainer container = new OracleContainer(DockerImageName.parse(
                System.getProperty("a2a.test.oracle.image", "gvenzl/oracle-xe:21-slim-faststart"))
                .asCompatibleSubstituteFor("gvenzl/oracle-xe"));
        String databaseName = System.getProperty("a2a.test.oracle.database");
        if (databaseName != null && !databaseName.equals("xepdb1")) {
            container.withDatabaseName(databaseName);
        }
        return container;
    }

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", DATABASE::getJdbcUrl);
        registry.add("spring.datasource.username", DATABASE::getUsername);
        registry.add("spring.datasource.password", DATABASE::getPassword);
        registry.add("spring.sql.init.schema-locations", () -> "classpath:db/oracle/a2a-task-schema.sql");
    }
}
