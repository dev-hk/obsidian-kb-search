package org.example.obsidiankbsearch.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Metadata information about the search execution
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SearchMetadata {

    /**
     * Execution time in milliseconds
     */
    private Long executionTimeMs;

    /**
     * Number of chunks retrieved from vector search
     */
    private Integer chunksRetrieved;

    /**
     * Number of chunks actually used in the context
     */
    private Integer chunksUsed;

    /**
     * Timestamp of the search execution
     */
    private String timestamp;
}
