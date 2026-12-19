package com.miproyecto.backend.config;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Configuration;
/** Caché de las listas de ubicación (Caffeine, ver spring.cache.* en application.properties). */
@Configuration @EnableCaching
public class CacheConfig {}
