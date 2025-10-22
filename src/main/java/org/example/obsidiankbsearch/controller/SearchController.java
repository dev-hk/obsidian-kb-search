package org.example.obsidiankbsearch.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.obsidiankbsearch.model.*;
import org.example.obsidiankbsearch.service.RagService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.stream.Collectors;

/**
 * REST Controller for RAG search operations
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Slf4j
public class SearchController {

    private final RagService ragService;

    /**
     * Perform RAG search on the Obsidian knowledge base
     *
     * @param request the search request containing query and parameters
     * @return search response with generated answer and sources
     */
    @PostMapping("/search")
    public ResponseEntity<SearchResponse> search(@RequestBody @Valid SearchRequest request) {
        log.info("Received search request: query='{}', topK={}", request.getQuery(), request.getTopK());

        try {
            // Record start time
            long startTime = System.currentTimeMillis();

            // Perform RAG search
            SearchResult searchResult = ragService.search(request);

            // Calculate execution time
            long executionTime = System.currentTimeMillis() - startTime;

            // Build metadata
            SearchMetadata metadata = SearchMetadata.builder()
                    .executionTimeMs(executionTime)
                    .chunksRetrieved(searchResult.getSources() != null ? searchResult.getSources().size() : 0)
                    .chunksUsed(searchResult.getSources() != null ? searchResult.getSources().size() : 0)
                    .timestamp(Instant.now().toString())
                    .build();

            // Build success response
            SearchResponse response = SearchResponse.builder()
                    .status("success")
                    .query(searchResult.getQuery())
                    .answer(searchResult.getAnswer())
                    .sources(searchResult.getSources())
                    .confidence(searchResult.getConfidence())
                    .metadata(metadata)
                    .build();

            log.info("Search completed successfully in {}ms, {} sources found",
                    executionTime, searchResult.getSources() != null ? searchResult.getSources().size() : 0);

            return ResponseEntity.ok(response);

        } catch (Exception e) {
            log.error("Error processing search request: {}", e.getMessage(), e);

            // Build error response
            SearchResponse errorResponse = SearchResponse.builder()
                    .status("error")
                    .query(request.getQuery())
                    .error("Internal Server Error")
                    .message("An error occurred while processing your search: " + e.getMessage())
                    .timestamp(Instant.now().toString())
                    .build();

            return ResponseEntity
                    .status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(errorResponse);
        }
    }

    /**
     * Handle validation errors
     *
     * @param ex the validation exception
     * @return error response with validation details
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<SearchResponse> handleValidationException(MethodArgumentNotValidException ex) {
        log.warn("Validation error: {}", ex.getMessage());

        // Collect all validation error messages
        String validationErrors = ex.getBindingResult()
                .getAllErrors()
                .stream()
                .map(error -> {
                    if (error instanceof FieldError) {
                        FieldError fieldError = (FieldError) error;
                        return fieldError.getField() + ": " + fieldError.getDefaultMessage();
                    }
                    return error.getDefaultMessage();
                })
                .collect(Collectors.joining(", "));

        // Build error response
        SearchResponse errorResponse = SearchResponse.builder()
                .status("error")
                .error("Bad Request")
                .message("Validation failed: " + validationErrors)
                .timestamp(Instant.now().toString())
                .build();

        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(errorResponse);
    }

    /**
     * Handle general exceptions
     *
     * @param ex the exception
     * @return error response
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<SearchResponse> handleGeneralException(Exception ex) {
        log.error("Unexpected error: {}", ex.getMessage(), ex);

        // Build error response
        SearchResponse errorResponse = SearchResponse.builder()
                .status("error")
                .error("Internal Server Error")
                .message("An unexpected error occurred: " + ex.getMessage())
                .timestamp(Instant.now().toString())
                .build();

        return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(errorResponse);
    }
}
