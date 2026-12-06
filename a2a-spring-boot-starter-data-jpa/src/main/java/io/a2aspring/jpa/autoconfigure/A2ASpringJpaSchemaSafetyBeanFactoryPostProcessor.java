package io.a2aspring.jpa.autoconfigure;

import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.core.PriorityOrdered;
import org.springframework.core.env.Environment;

/** Rechecks schema settings after application {@code @PropertySource} entries load, before JPA beans instantiate. */
final class A2ASpringJpaSchemaSafetyBeanFactoryPostProcessor implements BeanFactoryPostProcessor, PriorityOrdered {
    private final Environment environment;

    A2ASpringJpaSchemaSafetyBeanFactoryPostProcessor(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) {
        A2ASpringJpaSchemaSafety.validate(environment);
    }

    @Override
    public int getOrder() {
        return PriorityOrdered.HIGHEST_PRECEDENCE;
    }
}
