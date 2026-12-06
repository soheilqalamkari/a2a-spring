package io.a2aspring.jpa.autoconfigure;

import org.springframework.core.env.Environment;

/** Validates that opting into the adapter cannot activate ORM schema generation. */
final class A2ASpringJpaSchemaSafety {
    private A2ASpringJpaSchemaSafety() { }

    static void validate(Environment environment) {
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
