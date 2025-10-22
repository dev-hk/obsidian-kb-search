package org.example.obsidiankbsearch.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a source reference (citation) in search results
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SourceReference {

    /**
     * File path of the source document
     */
    private String filePath;

    /**
     * The chunk content
     */
    private String chunk;

    /**
     * Chunk index within the file
     */
    private Integer chunkIndex;

    /**
     * Similarity score (0.0 - 1.0, higher is more relevant)
     */
    private Double score;

    /**
     * Distance metric (lower is more similar)
     */
    private Double distance;
}
