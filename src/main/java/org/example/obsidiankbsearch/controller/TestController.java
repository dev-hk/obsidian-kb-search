package org.example.obsidiankbsearch.controller;

import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.model.ollama.OllamaChatModel;
import lombok.RequiredArgsConstructor;
import org.example.obsidiankbsearch.config.OllamaConfig;
import org.example.obsidiankbsearch.model.MarkdownFile;
import org.example.obsidiankbsearch.model.SearchRequest;
import org.example.obsidiankbsearch.model.SearchResult;
import org.example.obsidiankbsearch.model.SearchResultItem;
import org.example.obsidiankbsearch.repository.VectorDbRepository;
import org.example.obsidiankbsearch.service.EmbeddingService;
import org.example.obsidiankbsearch.service.RagService;
import org.example.obsidiankbsearch.service.VaultService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequiredArgsConstructor
public class TestController {

    private final OllamaConfig ollamaConfig;
    private final VaultService vaultService;
    private final EmbeddingService embeddingService;
    private final VectorDbRepository vectorDbRepository;
    private final RagService ragService;

    @GetMapping("/test-ollama")
    public String testOllama() {
        try {
            ChatLanguageModel chatModel = OllamaChatModel.builder()
                    .baseUrl(ollamaConfig.getBaseUrl())
                    .modelName(ollamaConfig.getGenerationModel())
                    .timeout(Duration.ofSeconds(ollamaConfig.getTimeoutSeconds()))
                    .build();

            String response = chatModel.generate("Say 'Hello from Ollama!' in one sentence.");
            return "Ollama Response: " + response;
        } catch (Exception e) {
            return "Error: " + e.getMessage();
        }
    }

    @GetMapping("/test-embedding")
    public String testEmbedding() {
        try {
            String testText = "This is a test sentence for embedding.";

            float[] embedding = embeddingService.generateEmbedding(testText);

            return String.format("Embedding generated successfully!\nDimension: %d\nFirst 5 values: [%.4f, %.4f, %.4f, %.4f, %.4f]",
                    embedding.length,
                    embedding[0], embedding[1], embedding[2], embedding[3], embedding[4]);
        } catch (Exception e) {
            return "Error: " + e.getMessage();
        }
    }

    @GetMapping("/test-vault")
    public String testVault() {
        try {
            List<MarkdownFile> files = vaultService.loadAllMarkdownFiles();

            StringBuilder result = new StringBuilder();
            result.append(String.format("Loaded %d markdown files\n\n", files.size()));

            files.stream()
                    .limit(5)
                    .forEach(file -> {
                        result.append(String.format("File: %s\n", file.getFileName()));
                        result.append(String.format("Path: %s\n", file.getFilePath()));
                        result.append(String.format("Content length: %d chars\n", file.getContent().length()));
                        result.append(String.format("Front matter: %s\n", file.getFrontMatter()));
                        result.append("---\n");
                    });

            return result.toString();
        } catch (Exception e) {
            return "Error: " + e.getMessage();
        }
    }

    @GetMapping("/test-search")
    public Map<String, Object> testSearch(@RequestParam(defaultValue = "What is Java?") String query,
                                          @RequestParam(defaultValue = "5") int topK,
                                          @RequestParam(required = false) Double minScore) {
        try {
            Map<String, Object> response = new HashMap<>();

            // Generate embedding for query using LangChain4j
            float[] queryEmbedding = embeddingService.generateEmbedding(query);
            response.put("queryEmbeddingDimension", queryEmbedding.length);

            // Search using LangChain4j ChromaEmbeddingStore with optional minScore
            List<SearchResultItem> results = vectorDbRepository.search(queryEmbedding, topK, minScore);

            response.put("status", "success");
            response.put("query", query);
            response.put("topK", topK);
            if (minScore != null) {
                response.put("minScore", minScore);
            }
            response.put("resultsCount", results.size());
            response.put("results", results);

            return response;

        } catch (Exception e) {
            Map<String, Object> errorResponse = new HashMap<>();
            errorResponse.put("status", "error");
            errorResponse.put("message", e.getMessage());
            return errorResponse;
        }
    }

    @GetMapping("/test-search-filter")
    public Map<String, Object> testSearchWithFilter(
            @RequestParam(defaultValue = "What is Java?") String query,
            @RequestParam(defaultValue = "5") int topK,
            @RequestParam(required = false) String filePath) {
        try {
            Map<String, Object> response = new HashMap<>();

            // Generate embedding for query
            float[] queryEmbedding = embeddingService.generateEmbedding(query);
            response.put("queryEmbeddingDimension", queryEmbedding.length);

            // Build metadata filter
            Map<String, Object> metadataFilter = null;
            if (filePath != null && !filePath.isEmpty()) {
                metadataFilter = new HashMap<>();
                metadataFilter.put("filePath", filePath);
            }

            // Search with filter
            List<SearchResultItem> results = vectorDbRepository.searchWithFilter(
                    queryEmbedding, topK, metadataFilter);

            response.put("status", "success");
            response.put("query", query);
            response.put("topK", topK);
            if (filePath != null) {
                response.put("filterFilePath", filePath);
            }
            response.put("resultsCount", results.size());
            response.put("results", results);

            return response;

        } catch (Exception e) {
            Map<String, Object> errorResponse = new HashMap<>();
            errorResponse.put("status", "error");
            errorResponse.put("message", e.getMessage());
            return errorResponse;
        }
    }

    @GetMapping("/test-rag")
    public Map<String, Object> testRag(
            @RequestParam(defaultValue = "What is Java?") String query,
            @RequestParam(defaultValue = "5") int topK,
            @RequestParam(required = false) Double scoreThreshold) {
        try {
            Map<String, Object> response = new HashMap<>();

            // Build search request
            SearchRequest searchRequest = SearchRequest.builder()
                    .query(query)
                    .topK(topK)
                    .scoreThreshold(scoreThreshold)
                    .build();

            // Perform RAG search
            long startTime = System.currentTimeMillis();
            SearchResult searchResult = ragService.search(searchRequest);
            long endTime = System.currentTimeMillis();

            response.put("status", "success");
            response.put("query", query);
            response.put("topK", topK);
            if (scoreThreshold != null) {
                response.put("scoreThreshold", scoreThreshold);
            }
            response.put("executionTimeMs", endTime - startTime);
            response.put("result", searchResult);

            return response;

        } catch (Exception e) {
            Map<String, Object> errorResponse = new HashMap<>();
            errorResponse.put("status", "error");
            errorResponse.put("message", e.getMessage());
            errorResponse.put("stackTrace", e.getClass().getName() + ": " + e.getMessage());
            return errorResponse;
        }
    }

    @GetMapping("/test-rag-with-filter")
    public Map<String, Object> testRagWithFilter(
            @RequestParam(defaultValue = "What is Java?") String query,
            @RequestParam(defaultValue = "5") int topK,
            @RequestParam(required = false) String filePath) {
        try {
            Map<String, Object> response = new HashMap<>();

            // Build metadata filter
            Map<String, Object> filters = null;
            if (filePath != null && !filePath.isEmpty()) {
                filters = new HashMap<>();
                filters.put("filePath", filePath);
            }

            // Build search request
            SearchRequest searchRequest = SearchRequest.builder()
                    .query(query)
                    .topK(topK)
                    .filters(filters)
                    .build();

            // Perform RAG search
            long startTime = System.currentTimeMillis();
            SearchResult searchResult = ragService.search(searchRequest);
            long endTime = System.currentTimeMillis();

            response.put("status", "success");
            response.put("query", query);
            response.put("topK", topK);
            if (filePath != null) {
                response.put("filterFilePath", filePath);
            }
            response.put("executionTimeMs", endTime - startTime);
            response.put("result", searchResult);

            return response;

        } catch (Exception e) {
            Map<String, Object> errorResponse = new HashMap<>();
            errorResponse.put("status", "error");
            errorResponse.put("message", e.getMessage());
            errorResponse.put("stackTrace", e.getClass().getName() + ": " + e.getMessage());
            return errorResponse;
        }
    }
}
