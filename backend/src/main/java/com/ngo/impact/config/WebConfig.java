package com.ngo.impact.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Path;
import java.nio.file.Paths;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Value("${app.upload.dir:uploads}")
    private String uploadDir;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // Expose ONLY public product images via /uploads/**; private admin documents & training files
        // remain outside this handler and are served exclusively through @PreAuthorize admin endpoints.
        Path productsPath = Paths.get(uploadDir, "products").toAbsolutePath().normalize();
        String pathStr = productsPath.toString().replace('\\', '/');
        if (!pathStr.endsWith("/")) {
            pathStr += "/";
        }
        String location = "file:" + pathStr;
        registry.addResourceHandler("/api/uploads/products/**", "/uploads/products/**")
                .addResourceLocations(location);
    }
}
