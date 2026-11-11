package com.catalog.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.mock.env.MockEnvironment;

class EnvFileEnvironmentPostProcessorTest {

    @Test
    void isRegisteredForSpringBoot4() throws Exception {
        var factories = new String(getClass().getClassLoader()
                .getResourceAsStream("META-INF/spring.factories")
                .readAllBytes());
        assertThat(factories).contains("org.springframework.boot.EnvironmentPostProcessor");
        assertThat(factories).contains(EnvFileEnvironmentPostProcessor.class.getName());
    }

    @Test
    void dotenvOverridesYamlDefaultsButNotOsEnvironment() {
        MockEnvironment environment = new MockEnvironment();
        environment.getPropertySources().addFirst(
                new MapPropertySource("applicationYaml", Map.of("APP_SEED_DEMO", "false")));

        EnvFileEnvironmentPostProcessor.insert(environment, Map.of("APP_SEED_DEMO", "true"));

        assertThat(environment.getProperty("APP_SEED_DEMO")).isEqualTo("true");
        assertThat(environment.getPropertySources().iterator().next().getName())
                .isEqualTo(EnvFileEnvironmentPostProcessor.PROPERTY_SOURCE_NAME);
    }

    @Test
    void dotenvSitsJustBelowSystemEnvironment() {
        StandardEnvironment environment = new StandardEnvironment();
        EnvFileEnvironmentPostProcessor.insert(environment, Map.of("APP_SEED_DEMO", "true"));

        String previous = null;
        for (org.springframework.core.env.PropertySource<?> source : environment.getPropertySources()) {
            if (EnvFileEnvironmentPostProcessor.PROPERTY_SOURCE_NAME.equals(source.getName())) {
                assertThat(previous).isEqualTo(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
                return;
            }
            previous = source.getName();
        }
        throw new AssertionError("dotenv property source was not registered");
    }
}
