package org.example.obsidiankbsearch.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Response model for RAG search API
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SearchResponse {

    /**
     * Status of the response: "success" or "error"
     */
    private String status;

    /**
     * The original query
     */
    private String query;

    /**
     * The generated answer from LLM
     */
    private String answer;

    /**
     * List of source references used to generate the answer
     */
    private List<SourceReference> sources;

    /**
     * Confidence score (0.0 - 1.0)
     */
    private Double confidence;

    /**
     * Metadata about the search execution
     */
    private SearchMetadata metadata;

    /**
     * Error message (only present when status is "error")
     */
    private String error;

    /**
     * Detailed error message (only present when status is "error")
     */
    private String message;

    /**
     * Timestamp of the error (only present when status is "error")
     */
    private String timestamp;
}
