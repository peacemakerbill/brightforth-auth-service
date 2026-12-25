package com.brightforth.auth.config;

import java.time.Duration;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Serves the logo used in emails at {@code /email-assets/}, so an email can link it instead of carrying it. The address in
 * an email carries a fingerprint of the picture, so it can be cached for a year.
 */
@Configuration
public class EmailPictureConfig implements WebMvcConfigurer {

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/email-assets/**")
                .addResourceLocations("classpath:/email-assets/")
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
    }
}
