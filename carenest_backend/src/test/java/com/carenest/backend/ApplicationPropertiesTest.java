package com.carenest.backend;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

import static org.assertj.core.api.Assertions.assertThat;

class ApplicationPropertiesTest {
    @ParameterizedTest
    @ValueSource(strings = {"", "dev", "prod", "dev,prod", "prod,dev"})
    void swaggerIsEnabledOnlyInDevelopmentWithoutProduction(String profiles) {
        var environment = isolatedEnvironment();
        if (!profiles.isEmpty()) {
            environment.setActiveProfiles(profiles.split(","));
        }

        ConfigDataEnvironmentPostProcessor.applyTo(environment);

        boolean enabled = profiles.equals("dev");
        assertThat(environment.getProperty("springdoc.api-docs.enabled", Boolean.class)).isEqualTo(enabled);
        assertThat(environment.getProperty("springdoc.swagger-ui.enabled", Boolean.class)).isEqualTo(enabled);
        assertThat(environment.getProperty("spring.jpa.hibernate.ddl-auto")).isEqualTo("validate");
        assertThat(environment.getProperty("spring.sql.init.mode")).isEqualTo("never");
        assertThat(environment.getProperty("spring.jpa.open-in-view", Boolean.class)).isFalse();
    }

    @Test
    void localEnvironmentImportAndJwtImportBothLoad() {
        var environment = isolatedEnvironment();
        environment.getPropertySources().addFirst(new MapPropertySource("test-process", Map.of(
                "spring.config.import", "file:./.env.example[.properties]",
                "JWT_SECRET", "fixture-value",
                "JWT_EXPIRATION_MS", "60000")));

        ConfigDataEnvironmentPostProcessor.applyTo(environment);

        assertThat(environment.getProperty("CORS_ALLOWED_ORIGINS")).isEqualTo("http://localhost:5173");
        assertThat(environment.getProperty("carenest.jwt.secret")).isEqualTo("fixture-value");
        assertThat(environment.getProperty("carenest.jwt.expiration-ms", Long.class)).isEqualTo(60000L);
    }

    private StandardEnvironment isolatedEnvironment() {
        var environment = new StandardEnvironment();
        environment.getPropertySources().remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        environment.getPropertySources().remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        return environment;
    }
}
