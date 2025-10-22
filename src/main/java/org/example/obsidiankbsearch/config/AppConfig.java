package org.example.obsidiankbsearch.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "obsidian")
@Data
public class AppConfig {

    private VaultConfig vault = new VaultConfig();

    @Data
    public static class VaultConfig {
        private String path;
    }
}
