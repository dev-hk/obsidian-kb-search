package org.example.obsidiankbsearch.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "chunking")
@Data
public class ChunkingConfig {

    private int size;
    private int overlap;
}
