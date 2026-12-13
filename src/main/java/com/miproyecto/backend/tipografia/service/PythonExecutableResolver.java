package com.miproyecto.backend.tipografia.service;

import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.Environment;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.StandardEnvironment;

/** Resolves the Python executable from Spring's property sources in one place. */
public final class PythonExecutableResolver {
    public static final String PROPERTY_NAME = "font.converter.python";
    public static final String ENVIRONMENT_VARIABLE = "FONT_CONVERTER_PYTHON";
    public static final String DEFAULT_EXECUTABLE = "python";

    private PythonExecutableResolver() {
    }

    public static Resolution resolve(Environment environment) {
        if (environment instanceof ConfigurableEnvironment configurable) {
            String systemProperty = sourceValue(configurable,
                    StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME, PROPERTY_NAME);
            if (systemProperty != null) {
                return new Resolution(nonBlankOrDefault(systemProperty), true);
            }

            String commandLineProperty = commandLineValue(configurable);
            if (commandLineProperty != null) {
                return new Resolution(nonBlankOrDefault(commandLineProperty), true);
            }

            String configValue = configValue(configurable);
            if (configValue != null && !DEFAULT_EXECUTABLE.equals(configValue.trim())) {
                return new Resolution(nonBlankOrDefault(configValue), true);
            }

            String environmentValue = sourceValue(configurable,
                    StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, ENVIRONMENT_VARIABLE);
            if (environmentValue != null) {
                return new Resolution(nonBlankOrDefault(environmentValue), true);
            }

            if (configValue != null) {
                return new Resolution(nonBlankOrDefault(configValue), false);
            }
        }

        String executable = environment.getProperty(PROPERTY_NAME, DEFAULT_EXECUTABLE).trim();
        return new Resolution(nonBlankOrDefault(executable), !DEFAULT_EXECUTABLE.equals(executable));
    }

    private static String sourceValue(ConfigurableEnvironment environment, String sourceName, String propertyName) {
        PropertySource<?> source = environment.getPropertySources().get(sourceName);
        return propertyValue(source, propertyName);
    }

    private static String commandLineValue(ConfigurableEnvironment environment) {
        for (PropertySource<?> source : environment.getPropertySources()) {
            if (source.getName().startsWith("commandLineArgs")) {
                String value = propertyValue(source, PROPERTY_NAME);
                if (value != null) {
                    return value;
                }
            }
        }
        return null;
    }

    private static String configValue(ConfigurableEnvironment environment) {
        for (PropertySource<?> source : environment.getPropertySources()) {
            if (StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME.equals(source.getName())
                    || StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME.equals(source.getName())
                    || source.getName().startsWith("commandLineArgs")
                    || "configurationProperties".equals(source.getName())) {
                continue;
            }
            String value = propertyValue(source, PROPERTY_NAME);
            if (value != null) {
                return value;
            }
        }
        return null;
    }

    private static String propertyValue(PropertySource<?> source, String key) {
        if (source == null) {
            return null;
        }
        Object value = source.getProperty(key);
        return value == null ? null : value.toString().trim();
    }

    private static String nonBlankOrDefault(String value) {
        return value == null || value.isBlank() ? DEFAULT_EXECUTABLE : value.trim();
    }

    public record Resolution(String executable, boolean explicitlyConfigured) {
    }
}
