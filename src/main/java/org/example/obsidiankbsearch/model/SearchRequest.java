package org.example.obsidiankbsearch.model;

import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;
import java.util.Set;

/**
 * Request model for RAG search
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SearchRequest {

    /**
     * The question or query to search for
     */
    @NotBlank(message = "Query is required and cannot be blank")
    @Size(min = 1, max = 1000, message = "Query must be between 1 and 1000 characters")
    private String query;

    /**
     * Number of top results to return (default: 5)
     */
    @Min(value = 1, message = "topK must be at least 1")
    @Max(value = 20, message = "topK must be at most 20")
    @Builder.Default
    private Integer topK = 5;

    /**
     * Minimum similarity score threshold (0.0 - 1.0)
     * Results below this threshold will be filtered out
     */
    @DecimalMin(value = "0.0", message = "scoreThreshold must be between 0.0 and 1.0")
    @DecimalMax(value = "1.0", message = "scoreThreshold must be between 0.0 and 1.0")
    private Double scoreThreshold;

    /**
     * Optional metadata filters
     * Example: {"filePath": "note1.md"} to search only in specific file
     */
    private Map<String, Object> filters;

    /**
     * Optional tags to filter search results
     * Example: ["Java", "プログラミング"]
     */
    private Set<String> tags;

    /**
     * Tag filter operator: "AND" or "OR" (default: "OR")
     */
    @Builder.Default
    private String tagOperator = "OR";
}
