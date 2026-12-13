package com.miproyecto.backend.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.StandardEnvironment;

class SupabasePropertiesTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(TestConfig.class)
            .withInitializer(context -> {
                context.getEnvironment().getPropertySources()
                        .remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
                context.getEnvironment().getPropertySources()
                        .remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
            });

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(SupabaseProperties.class)
    static class TestConfig {
    }

    @Test
    void bindsAllProperties() {
        runner.withPropertyValues(
                        "supabase.url=https://example.supabase.co",
                        "supabase.secret-key=sb_secret_xxx",
                        "supabase.bucket-private=fuentes-tipograficas",
                        "supabase.bucket-preview=fuentes-previews")
                .run(context -> {
                    assertThat(context).hasSingleBean(SupabaseProperties.class);
                    SupabaseProperties props = context.getBean(SupabaseProperties.class);
                    assertThat(props.getUrl()).isEqualTo("https://example.supabase.co");
                    assertThat(props.getSecretKey()).isEqualTo("sb_secret_xxx");
                    assertThat(props.getBucketPrivate()).isEqualTo("fuentes-tipograficas");
                    assertThat(props.getBucketPreview()).isEqualTo("fuentes-previews");
                    assertThat(props.toString()).doesNotContain("sb_secret_xxx");
                });
    }

    @Test
    void failsWhenSecretKeyIsMissing() {
        runner.withPropertyValues(
                        "supabase.url=https://example.supabase.co",
                        "supabase.bucket-private=fuentes-tipograficas",
                        "supabase.bucket-preview=fuentes-previews")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void failsWhenSecretKeyIsBlank() {
        runner.withPropertyValues(
                        "supabase.url=https://example.supabase.co",
                        "supabase.secret-key=",
                        "supabase.bucket-private=fuentes-tipograficas",
                        "supabase.bucket-preview=fuentes-previews")
                .run(context -> assertThat(context).hasFailed());
    }
}
