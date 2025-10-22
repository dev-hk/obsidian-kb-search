package org.example.obsidiankbsearch.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MarkdownFile {

    private String filePath;
    private String fileName;
    private String content;
    private Map<String, Object> frontMatter;
    private LocalDateTime lastModified;
    private String fileHash;  // SHA-256 hash for change detection
}
