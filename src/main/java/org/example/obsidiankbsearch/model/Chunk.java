package org.example.obsidiankbsearch.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Set;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Chunk {

    private String id;
    private String filePath;
    private String content;
    private Map<String, Object> metadata;
    private LocalDateTime createdAt;
    private int chunkIndex;
    private Set<String> tags;
    private String fileHash;  // SHA-256 hash of the source file
}
