package jupas.api;

import jupas.core.JupasBusinessConfig;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * CORS 白名单配置：仅放行 application.yml 中 jupas.business.allowed-origins 列出的来源域名。
 */
@Configuration
public class CorsConfig implements WebMvcConfigurer {

    private final JupasBusinessConfig config;

    public CorsConfig(JupasBusinessConfig config) {
        this.config = config;
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        String[] origins = config.getAllowedOrigins().toArray(new String[0]);
        registry.addMapping("/v1/**")
                .allowedOrigins(origins)
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("Content-Type", "Authorization", "X-API-Key")
                .allowCredentials(true)
                .maxAge(3600);
    }
}
