package org.example.obsidiankbsearch.repository;

import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.EmbeddingSearchResult;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.chroma.ChromaEmbeddingStore;
import dev.langchain4j.store.embedding.filter.Filter;
import dev.langchain4j.store.embedding.filter.comparison.IsEqualTo;
import lombok.extern.slf4j.Slf4j;
import org.example.obsidiankbsearch.model.Chunk;
import org.example.obsidiankbsearch.model.SearchResultItem;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Repository
public class VectorDbRepository {

    private final EmbeddingStore<TextSegment> embeddingStore;
    private final String collectionName;
    private final String baseUrl;
    private final HttpClient httpClient;

    public VectorDbRepository(
            @Value("${chromadb.base-url}") String baseUrl,
            @Value("${chromadb.collection-name}") String collectionName) {
        this.baseUrl = baseUrl;
        this.collectionName = collectionName;
        this.httpClient = HttpClient.newHttpClient();
        this.embeddingStore = ChromaEmbeddingStore.builder()
                .baseUrl(baseUrl)
                .collectionName(collectionName)
                .build();

        log.info("LangChain4j ChromaEmbeddingStore initialized: {} at {}", collectionName, baseUrl);
    }

    /**
     * Add chunks with their embeddings to the vector store
     *
     * @param chunks List of chunks to add
     * @param embeddings Map of chunk ID to embedding vector
     */
    public void addChunks(List<Chunk> chunks, Map<String, float[]> embeddings) {
        try {
            List<String> ids = new ArrayList<>();
            List<Embedding> embeddingsList = new ArrayList<>();
            List<TextSegment> segments = new ArrayList<>();

            for (Chunk chunk : chunks) {
                String chunkId = chunk.getId();
                if (!embeddings.containsKey(chunkId)) {
                    log.warn("No embedding found for chunk: {}", chunkId);
                    continue;
                }

                // Prepare metadata
                Map<String, Object> metadataMap = new HashMap<>();
                metadataMap.put("filePath", chunk.getFilePath());
                metadataMap.put("chunkIndex", chunk.getChunkIndex());
                metadataMap.put("createdAt", chunk.getCreatedAt().toString());

                // Add file hash for change detection
                if (chunk.getFileHash() != null) {
                    metadataMap.put("fileHash", chunk.getFileHash());
                }

                // Add tags if present
                if (chunk.getTags() != null && !chunk.getTags().isEmpty()) {
                    metadataMap.put("tags", String.join(",", chunk.getTags()));
                }

                if (chunk.getMetadata() != null) {
                    metadataMap.putAll(chunk.getMetadata());
                }

                // Create TextSegment with metadata
                TextSegment segment = TextSegment.from(chunk.getContent(), Metadata.from(metadataMap));

                ids.add(chunkId);
                embeddingsList.add(Embedding.from(embeddings.get(chunkId)));
                segments.add(segment);
            }

            if (!ids.isEmpty()) {
                // LangChain4j EmbeddingStore: add embeddings with text segments
                // Note: IDs are auto-generated, so ensure collection is cleared before reindexing
                embeddingStore.addAll(embeddingsList, segments);
                log.info("Added {} chunks to ChromaDB collection", ids.size());
            } else {
                log.warn("No valid chunks to add to collection");
            }

        } catch (Exception e) {
            log.error("Failed to add chunks to collection: {}", e.getMessage(), e);
            throw new RuntimeException("Failed to add chunks to collection", e);
        }
    }

    /**
     * Search for similar text segments using embedding
     *
     * @param queryEmbedding The query embedding vector
     * @param topK Number of results to return
     * @param minScore Minimum similarity score (optional)
     * @return List of search results
     */
    public List<SearchResultItem> search(float[] queryEmbedding, int topK, Double minScore) {
        try {
            Embedding embedding = Embedding.from(queryEmbedding);

            EmbeddingSearchRequest.EmbeddingSearchRequestBuilder requestBuilder = EmbeddingSearchRequest.builder()
                    .queryEmbedding(embedding)
                    .maxResults(topK);

            if (minScore != null) {
                requestBuilder.minScore(minScore);
            }

            EmbeddingSearchResult<TextSegment> searchResult = embeddingStore.search(requestBuilder.build());

            List<SearchResultItem> results = new ArrayList<>();
            for (EmbeddingMatch<TextSegment> match : searchResult.matches()) {
                TextSegment segment = match.embedded();
                Metadata metadata = segment.metadata();

                // Convert metadata to String map
                Map<String, String> stringMetadata = new HashMap<>();
                if (metadata != null) {
                    metadata.toMap().forEach((key, value) -> {
                        stringMetadata.put(key, value != null ? value.toString() : "");
                    });
                }

                SearchResultItem item = SearchResultItem.builder()
                        .id(match.embeddingId())
                        .content(segment.text())
                        .distance(1.0 - match.score()) // LangChain4j returns similarity score (0-1), convert to distance
                        .metadata(stringMetadata)
                        .build();

                results.add(item);
            }

            log.info("Found {} results for embedding search", results.size());
            return results;

        } catch (Exception e) {
            log.error("Failed to search collection: {}", e.getMessage(), e);
            throw new RuntimeException("Failed to search collection", e);
        }
    }

    /**
     * Search with metadata filters
     *
     * @param queryEmbedding The query embedding
     * @param topK Number of results
     * @param metadataFilter Metadata filter (key-value pairs)
     * @return List of search results
     */
    public List<SearchResultItem> searchWithFilter(
            float[] queryEmbedding,
            int topK,
            Map<String, Object> metadataFilter) {
        try {
            Embedding embedding = Embedding.from(queryEmbedding);

            EmbeddingSearchRequest.EmbeddingSearchRequestBuilder requestBuilder = EmbeddingSearchRequest.builder()
                    .queryEmbedding(embedding)
                    .maxResults(topK);

            // Build filter from metadata map if provided
            if (metadataFilter != null && !metadataFilter.isEmpty()) {
                Filter filter = buildFilter(metadataFilter);
                requestBuilder.filter(filter);
            }

            EmbeddingSearchResult<TextSegment> searchResult = embeddingStore.search(requestBuilder.build());

            List<SearchResultItem> results = new ArrayList<>();
            for (EmbeddingMatch<TextSegment> match : searchResult.matches()) {
                TextSegment segment = match.embedded();
                Metadata metadata = segment.metadata();

                Map<String, String> stringMetadata = new HashMap<>();
                if (metadata != null) {
                    metadata.toMap().forEach((key, value) -> {
                        stringMetadata.put(key, value != null ? value.toString() : "");
                    });
                }

                SearchResultItem item = SearchResultItem.builder()
                        .id(match.embeddingId())
                        .content(segment.text())
                        .distance(1.0 - match.score())
                        .metadata(stringMetadata)
                        .build();

                results.add(item);
            }

            log.info("Found {} results for filtered embedding search", results.size());
            return results;

        } catch (Exception e) {
            log.error("Failed to search with filter: {}", e.getMessage(), e);
            throw new RuntimeException("Failed to search with filter", e);
        }
    }

    /**
     * Build a Filter from metadata key-value pairs
     * Currently supports equality filters only (AND logic)
     *
     * @param metadataFilter Map of metadata key-value pairs
     * @return Filter object for LangChain4j
     */
    private Filter buildFilter(Map<String, Object> metadataFilter) {
        if (metadataFilter == null || metadataFilter.isEmpty()) {
            return null;
        }

        // For now, we support simple equality filters with AND logic
        // If multiple filters are provided, they are combined with AND
        List<Filter> filters = new ArrayList<>();

        for (Map.Entry<String, Object> entry : metadataFilter.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();

            // Create an IsEqualTo filter for each key-value pair
            filters.add(new IsEqualTo(key, value));
        }

        // If only one filter, return it directly
        if (filters.size() == 1) {
            return filters.get(0);
        }

        // Combine multiple filters with AND logic
        Filter combinedFilter = filters.get(0);
        for (int i = 1; i < filters.size(); i++) {
            combinedFilter = combinedFilter.and(filters.get(i));
        }

        return combinedFilter;
    }

    /**
     * Remove all embeddings from the collection by deleting and recreating it
     * Uses ChromaDB REST API directly
     */
    public void clearCollection() {
        try {
            // Step 1: Delete the collection
            String deleteUrl = baseUrl + "/api/v1/collections/" + collectionName;
            HttpRequest deleteRequest = HttpRequest.newBuilder()
                    .uri(URI.create(deleteUrl))
                    .DELETE()
                    .build();

            HttpResponse<String> deleteResponse = httpClient.send(deleteRequest, HttpResponse.BodyHandlers.ofString());

            if (deleteResponse.statusCode() == 200 || deleteResponse.statusCode() == 404) {
                log.info("Collection {} deleted successfully (or didn't exist)", collectionName);
            } else {
                log.warn("Failed to delete collection {}: {} - {}",
                        collectionName, deleteResponse.statusCode(), deleteResponse.body());
            }

            // Step 2: Recreate the collection
            // Note: The LangChain4j ChromaEmbeddingStore will automatically create the collection
            // on next add operation, so we don't need to explicitly recreate it here

            log.info("Collection {} cleared successfully", collectionName);

        } catch (IOException | InterruptedException e) {
            log.error("Failed to clear collection {}: {}", collectionName, e.getMessage(), e);
            throw new RuntimeException("Failed to clear collection", e);
        }
    }

    /**
     * Get the underlying EmbeddingStore
     *
     * @return The EmbeddingStore instance
     */
    public EmbeddingStore<TextSegment> getEmbeddingStore() {
        return embeddingStore;
    }
}
