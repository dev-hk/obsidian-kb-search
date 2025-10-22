package org.example.obsidiankbsearch.service;

import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.model.ollama.OllamaChatModel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.obsidiankbsearch.config.OllamaConfig;
import org.example.obsidiankbsearch.model.SearchRequest;
import org.example.obsidiankbsearch.model.SearchResult;
import org.example.obsidiankbsearch.model.SearchResultItem;
import org.example.obsidiankbsearch.model.SourceReference;
import org.example.obsidiankbsearch.repository.VectorDbRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Service for RAG (Retrieval Augmented Generation)
 * Combines vector search with LLM generation to answer questions
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RagService {

    private final EmbeddingService embeddingService;
    private final VectorDbRepository vectorDbRepository;
    private final OllamaConfig ollamaConfig;

    @Value("${rag.context.max-chunks:5}")
    private int maxContextChunks;

    @Value("${rag.context.max-length:3000}")
    private int maxContextLength;

    /**
     * Perform RAG search: retrieve relevant chunks and generate answer
     *
     * @param request the search request containing query and parameters
     * @return search result with generated answer and sources
     */
    public SearchResult search(SearchRequest request) {
        log.info("Processing RAG search for query: {}", request.getQuery());

        // 1. Generate embedding for the query
        float[] queryEmbedding = embeddingService.generateEmbedding(request.getQuery());

        // 2. Search for relevant chunks
        List<SearchResultItem> searchResults;

        // Build combined filters (including tags)
        Map<String, Object> combinedFilters = new HashMap<>();
        if (request.getFilters() != null) {
            combinedFilters.putAll(request.getFilters());
        }

        // Add tag filters if present
        if (request.getTags() != null && !request.getTags().isEmpty()) {
            // Note: For now, we'll filter tags post-search
            // ChromaDB tag filtering would require specific implementation
        }

        if (!combinedFilters.isEmpty()) {
            searchResults = vectorDbRepository.searchWithFilter(
                    queryEmbedding,
                    Math.min(request.getTopK(), maxContextChunks),
                    combinedFilters
            );
        } else {
            searchResults = vectorDbRepository.search(
                    queryEmbedding,
                    Math.min(request.getTopK(), maxContextChunks),
                    request.getScoreThreshold()
            );
        }

        // Filter by tags if specified
        if (request.getTags() != null && !request.getTags().isEmpty()) {
            searchResults = filterByTags(searchResults, request.getTags(), request.getTagOperator());
        }

        log.info("Found {} relevant chunks", searchResults.size());

        // 3. Build context from search results
        String context = buildContext(searchResults);

        // 4. Generate prompt
        String prompt = buildPrompt(request.getQuery(), context);

        // 5. Generate answer using LLM
        String answer = generateAnswer(prompt);

        // 6. Format source references
        List<SourceReference> sources = formatSources(searchResults);

        // 7. Calculate confidence (average of top scores)
        Double confidence = calculateConfidence(searchResults);

        return SearchResult.builder()
                .answer(answer)
                .sources(sources)
                .confidence(confidence)
                .query(request.getQuery())
                .build();
    }

    /**
     * Build context string from search results
     * Combines multiple chunks with file path information
     *
     * @param searchResults the list of search results
     * @return formatted context string
     */
    public String buildContext(List<SearchResultItem> searchResults) {
        if (searchResults.isEmpty()) {
            return "関連する情報が見つかりませんでした。";
        }

        StringBuilder context = new StringBuilder();
        int totalLength = 0;
        int chunkCount = 0;

        for (SearchResultItem result : searchResults) {
            // Extract file path from metadata
            String filePath = result.getMetadata() != null
                    ? result.getMetadata().getOrDefault("filePath", "Unknown")
                    : "Unknown";

            String chunkIndex = result.getMetadata() != null
                    ? result.getMetadata().getOrDefault("chunkIndex", "0")
                    : "0";

            // Format chunk with source information
            String chunkText = String.format(
                    "[出典: %s (チャンク#%s)]\n%s\n\n",
                    filePath,
                    chunkIndex,
                    result.getContent()
            );

            // Check if adding this chunk would exceed max length
            if (totalLength + chunkText.length() > maxContextLength) {
                log.debug("Context length limit reached at {} chars, stopping at {} chunks",
                        totalLength, chunkCount);
                break;
            }

            context.append(chunkText);
            totalLength += chunkText.length();
            chunkCount++;
        }

        log.debug("Built context with {} chunks, total length: {} chars", chunkCount, totalLength);
        return context.toString();
    }

    /**
     * Build prompt with template for LLM
     * Combines the user query with retrieved context
     *
     * @param query the user's question
     * @param context the retrieved context
     * @return formatted prompt
     */
    public String buildPrompt(String query, String context) {
        return String.format("""
                以下は、あなたが回答するために参考にすべき関連情報です：

                %s

                上記の情報を参考にして、以下の質問に答えてください。
                情報に含まれていない内容については推測せず、「提供された情報からは分かりません」と答えてください。
                回答は簡潔で分かりやすく、日本語で答えてください。

                質問: %s

                回答:""",
                context,
                query
        );
    }

    /**
     * Generate answer using LLM
     *
     * @param prompt the prompt to send to LLM
     * @return generated answer
     */
    public String generateAnswer(String prompt) {
        try {
            log.debug("Generating answer using model: {}", ollamaConfig.getGenerationModel());

            ChatLanguageModel chatModel = OllamaChatModel.builder()
                    .baseUrl(ollamaConfig.getBaseUrl())
                    .modelName(ollamaConfig.getGenerationModel())
                    .timeout(Duration.ofSeconds(ollamaConfig.getTimeoutSeconds()))
                    .build();

            String answer = chatModel.generate(prompt);
            log.info("Generated answer length: {} chars", answer.length());

            return answer;
        } catch (Exception e) {
            log.error("Error generating answer: {}", e.getMessage(), e);
            return "申し訳ございません。回答の生成中にエラーが発生しました: " + e.getMessage();
        }
    }

    /**
     * Format search results into source references
     *
     * @param searchResults the list of search results
     * @return list of source references
     */
    public List<SourceReference> formatSources(List<SearchResultItem> searchResults) {
        return searchResults.stream()
                .map(result -> {
                    String filePath = result.getMetadata() != null
                            ? result.getMetadata().getOrDefault("filePath", "Unknown")
                            : "Unknown";

                    String chunkIndexStr = result.getMetadata() != null
                            ? result.getMetadata().getOrDefault("chunkIndex", "0")
                            : "0";

                    Integer chunkIndex = 0;
                    try {
                        chunkIndex = Integer.parseInt(chunkIndexStr);
                    } catch (NumberFormatException e) {
                        log.warn("Invalid chunk index: {}", chunkIndexStr);
                    }

                    // Convert distance to similarity score (1 / (1 + distance))
                    double score = 1.0 / (1.0 + result.getDistance());

                    return SourceReference.builder()
                            .filePath(filePath)
                            .chunk(result.getContent())
                            .chunkIndex(chunkIndex)
                            .distance(result.getDistance())
                            .score(score)
                            .build();
                })
                .collect(Collectors.toList());
    }

    /**
     * Calculate confidence score based on search results
     * Uses average of similarity scores
     *
     * @param searchResults the list of search results
     * @return confidence score (0.0 - 1.0)
     */
    private Double calculateConfidence(List<SearchResultItem> searchResults) {
        if (searchResults.isEmpty()) {
            return 0.0;
        }

        double avgScore = searchResults.stream()
                .mapToDouble(result -> 1.0 / (1.0 + result.getDistance()))
                .average()
                .orElse(0.0);

        return Math.min(1.0, Math.max(0.0, avgScore));
    }

    /**
     * Filter search results by tags
     *
     * @param searchResults the list of search results
     * @param requestedTags the tags to filter by
     * @param operator "AND" or "OR"
     * @return filtered search results
     */
    private List<SearchResultItem> filterByTags(List<SearchResultItem> searchResults,
                                                 Set<String> requestedTags,
                                                 String operator) {
        if (requestedTags == null || requestedTags.isEmpty()) {
            return searchResults;
        }

        boolean isAndOperator = "AND".equalsIgnoreCase(operator);

        return searchResults.stream()
                .filter(result -> {
                    if (result.getMetadata() == null) {
                        return false;
                    }

                    String tagsStr = result.getMetadata().get("tags");
                    if (tagsStr == null || tagsStr.isEmpty()) {
                        return false;
                    }

                    Set<String> itemTags = new HashSet<>(Arrays.asList(tagsStr.split(",")));

                    if (isAndOperator) {
                        // AND: item must have ALL requested tags
                        return itemTags.containsAll(requestedTags);
                    } else {
                        // OR: item must have AT LEAST ONE requested tag
                        return requestedTags.stream().anyMatch(itemTags::contains);
                    }
                })
                .collect(Collectors.toList());
    }
}
