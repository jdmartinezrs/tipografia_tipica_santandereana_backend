package com.miproyecto.backend.config;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties(prefix = "supabase")
@Validated
public class SupabaseProperties {

    @NotBlank
    private String url;

    @NotBlank
    private String secretKey;

    @NotBlank
    private String bucketPrivate;

    @NotBlank
    private String bucketPreview;

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getSecretKey() {
        return secretKey;
    }

    public void setSecretKey(String secretKey) {
        this.secretKey = secretKey;
    }

    public String getBucketPrivate() {
        return bucketPrivate;
    }

    public void setBucketPrivate(String bucketPrivate) {
        this.bucketPrivate = bucketPrivate;
    }

    public String getBucketPreview() {
        return bucketPreview;
    }

    public void setBucketPreview(String bucketPreview) {
        this.bucketPreview = bucketPreview;
    }

    @Override
    public String toString() {
        return "SupabaseProperties{" +
                "url='" + url + '\'' +
                ", secretKey='***'" +
                ", bucketPrivate='" + bucketPrivate + '\'' +
                ", bucketPreview='" + bucketPreview + '\'' +
                '}';
    }
}
