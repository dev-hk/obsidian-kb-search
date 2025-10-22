package org.example.obsidiankbsearch.service;

import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.ollama.OllamaEmbeddingModel;
import dev.langchain4j.model.output.Response;
import lombok.extern.slf4j.Slf4j;
import org.example.obsidiankbsearch.config.OllamaConfig;
import org.springframework.stereotype.Service;

import java.time.Duration;

@Slf4j
@Service
public class EmbeddingService {

    private final EmbeddingModel embeddingModel;

    public EmbeddingService(OllamaConfig ollamaConfig) {
        this.embeddingModel = OllamaEmbeddingModel.builder()
                .baseUrl(ollamaConfig.getBaseUrl())
                .modelName(ollamaConfig.getEmbeddingModel())
                .timeout(Duration.ofSeconds(ollamaConfig.getTimeoutSeconds()))
                .build();

        log.info("LangChain4j OllamaEmbeddingModel initialized: {}", ollamaConfig.getEmbeddingModel());
    }

    /**
     * Generate embedding for a single text
     *
     * @param text The text to embed
     * @return Embedding vector as float array
     */
    public float[] generateEmbedding(String text) {
        log.debug("Generating embedding for text of length: {}", text.length());

        Response<Embedding> response = embeddingModel.embed(text);
        return response.content().vector();
    }

    /**
     * Get the underlying LangChain4j EmbeddingModel
     * This is useful for direct integration with LangChain4j components
     *
     * @return The EmbeddingModel instance
     */
    public EmbeddingModel getEmbeddingModel() {
        return embeddingModel;
    }
}
