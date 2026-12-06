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
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.transaction.PlatformTransactionManager;

@AutoConfiguration(beforeName = "io.a2aspring.web.A2AWebAutoConfiguration")
@AutoConfigurationPackage(basePackageClasses = io.a2aspring.jpa.A2ATaskEntity.class)
@ConditionalOnClass({EntityManager.class, SpringJpaTaskStore.class})
@ConditionalOnProperty(prefix = "a2a.task-store.jpa", name = "enabled", havingValue = "true")
public class A2ASpringJpaAutoConfiguration {
    @Bean
    static BeanFactoryPostProcessor a2aJpaSchemaSafetyBeanFactoryPostProcessor(Environment environment) {
        return new A2ASpringJpaSchemaSafetyBeanFactoryPostProcessor(environment);
    }

    @Bean
    @ConditionalOnMissingBean(TaskStore.class)
    SpringJpaTaskStore a2aJpaTaskStore(EntityManager entityManager,
                                        PlatformTransactionManager transactionManager,
                                        Environment environment) {
        A2ASpringJpaSchemaSafety.validate(environment);
        long gracePeriodSeconds = environment.getProperty("a2a.replication.grace-period-seconds", Long.class,
                SpringJpaTaskStore.DEFAULT_REPLICATION_GRACE_PERIOD_SECONDS);
        if (gracePeriodSeconds < 0) {
            throw new IllegalStateException("a2a.replication.grace-period-seconds must not be negative");
        }
        return new SpringJpaTaskStore(entityManager, transactionManager, gracePeriodSeconds);
    }

}
