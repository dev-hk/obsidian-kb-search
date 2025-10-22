package org.example.obsidiankbsearch.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * RAG search result containing generated answer and source references
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SearchResult {

    /**
     * The generated answer from LLM
     */
    private String answer;

    /**
     * List of source references used to generate the answer
     */
    private List<SourceReference> sources;

    /**
     * Confidence score (optional, can be based on similarity scores)
     */
    private Double confidence;

    /**
     * The original query
     */
    private String query;
}
