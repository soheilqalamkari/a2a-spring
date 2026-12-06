package io.a2aspring.jpa.autoconfigure;

import io.a2aspring.jpa.SpringJpaTaskStore;
import jakarta.persistence.EntityManager;
import org.a2aproject.sdk.server.tasks.TaskStateProvider;
import org.a2aproject.sdk.server.tasks.TaskStore;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.core.env.Environment;
import org.springframework.transaction.PlatformTransactionManager;

@AutoConfiguration(beforeName = "io.a2aspring.web.A2AWebAutoConfiguration")
@AutoConfigurationPackage(basePackageClasses = io.a2aspring.jpa.A2ATaskEntity.class)
@ConditionalOnClass({EntityManager.class, SpringJpaTaskStore.class})
@ConditionalOnProperty(prefix = "a2a.task-store.jpa", name = "enabled", havingValue = "true")
public class A2ASpringJpaAutoConfiguration {
    @Bean
    @ConditionalOnMissingBean(TaskStore.class)
    SpringJpaTaskStore a2aJpaTaskStore(EntityManager entityManager,
                                        PlatformTransactionManager transactionManager,
                                        Environment environment) {
        requireNonDestructiveSchemaMode(environment);
        return new SpringJpaTaskStore(entityManager, transactionManager);
    }

    private static void requireNonDestructiveSchemaMode(Environment environment) {
        String ddlAuto = environment.getProperty("spring.jpa.hibernate.ddl-auto");
        if (ddlAuto == null || !(ddlAuto.equalsIgnoreCase("none") || ddlAuto.equalsIgnoreCase("validate"))) {
            throw new IllegalStateException("a2a.task-store.jpa.enabled=true requires an explicit "
                    + "spring.jpa.hibernate.ddl-auto=none or validate. The adapter never creates, updates, "
                    + "or drops application database schema.");
        }
        if (environment.getProperty("spring.jpa.generate-ddl", Boolean.class, false)) {
            throw new IllegalStateException("a2a.task-store.jpa.enabled=true requires "
                    + "spring.jpa.generate-ddl=false; the adapter never generates database schema");
        }
        for (String property : new String[]{"hibernate.hbm2ddl.auto",
                "spring.jpa.properties.hibernate.hbm2ddl.auto",
                "jakarta.persistence.schema-generation.database.action",
                "spring.jpa.properties.jakarta.persistence.schema-generation.database.action",
                "javax.persistence.schema-generation.database.action",
                "spring.jpa.properties.javax.persistence.schema-generation.database.action"}) {
            String value = environment.getProperty(property);
            if (value != null && !value.equalsIgnoreCase("none") && !value.equalsIgnoreCase("validate")) {
                throw new IllegalStateException("a2a.task-store.jpa.enabled=true forbids destructive schema "
                        + "generation property " + property + "=" + value);
            }
        }
    }
}
