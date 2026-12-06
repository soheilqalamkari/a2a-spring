package io.a2aspring.jpa.autoconfigure;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;

/** Rejects unsafe Hibernate schema settings before JPA creates its EntityManagerFactory. */
public final class A2ASpringJpaSchemaSafetyEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {
    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (environment.getProperty("a2a.task-store.jpa.enabled", Boolean.class, false)) {
            A2ASpringJpaSchemaSafety.validate(environment);
        }
    }

    @Override
    public int getOrder() {
        return ConfigDataEnvironmentPostProcessor.ORDER + 1;
    }
}
