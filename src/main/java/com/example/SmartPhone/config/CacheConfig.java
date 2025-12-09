package com.example.SmartPhone.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.cache.CacheManager;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class CacheConfig {
    
    private static final Logger log = LoggerFactory.getLogger(CacheConfig.class);
    private final CacheManager cacheManager;
    
    public CacheConfig(CacheManager cacheManager) {
        this.cacheManager = cacheManager;
    }
    
    @EventListener(ApplicationReadyEvent.class)
    public void clearCacheOnStartup() {
        log.info("🗑️ Clearing all caches on application startup...");
        cacheManager.getCacheNames().forEach(cacheName -> {
            var cache = cacheManager.getCache(cacheName);
            if (cache != null) {
                cache.clear();
                log.info("✅ Cleared cache: {}", cacheName);
            }
        });
        log.info("🎉 All caches cleared! Fresh data will be loaded.");
    }
}
