package org.example.obsidiankbsearch.controller;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.obsidiankbsearch.model.*;
import org.example.obsidiankbsearch.repository.VectorDbRepository;
import org.example.obsidiankbsearch.service.ChunkService;
import org.example.obsidiankbsearch.service.EmbeddingService;
import org.example.obsidiankbsearch.service.VaultService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@RestController
@RequestMapping("/api/index")
@RequiredArgsConstructor
public class IndexController {

    private final VaultService vaultService;
    private final ChunkService chunkService;
    private final EmbeddingService embeddingService;
    private final VectorDbRepository vectorDbRepository;

    @PostMapping
    public ResponseEntity<IndexResponse> indexVault(@RequestBody(required = false) IndexRequest request) {
        try {
            // Handle null request (empty body)
            if (request == null) {
                request = new IndexRequest(null, false);
            }

            // Use vaultPath from request if provided, otherwise use configured path
            String vaultPath = (request.getVaultPath() != null && !request.getVaultPath().isEmpty())
                    ? request.getVaultPath()
                    : null;

            log.info("Starting indexing for vault: {}", vaultPath != null ? vaultPath : "configured path");

            // Clear collection if force reindex is requested
            if (request.isForceReindex()) {
                log.info("Force reindex requested, clearing existing collection");
                vectorDbRepository.clearCollection();
                log.info("Collection cleared successfully");
            }

            // Read all markdown files from vault
            log.info("DEBUG: vaultPath={}, will use loadAllMarkdownFiles={}", vaultPath, vaultPath == null);
            List<MarkdownFile> files = vaultPath != null
                    ? vaultService.loadMarkdownFiles(vaultPath)
                    : vaultService.loadAllMarkdownFiles();
            log.info("Loaded {} markdown files", files.size());

            if (files.isEmpty()) {
                log.warn("No files loaded! Check vault path configuration.");
            } else {
                log.info("First file: {}", files.get(0).getFilePath());
            }

            if (files.isEmpty()) {
                return ResponseEntity.ok(IndexResponse.builder()
                        .status("success")
                        .filesProcessed(0)
                        .chunksCreated(0)
                        .message("No markdown files found in vault")
                        .build());
            }

            // Process files one by one to reduce memory usage
            int totalChunksCreated = 0;
            int filesProcessed = 0;
            int maxChunksPerBatch = 10; // Process maximum 10 chunks at a time

            for (MarkdownFile file : files) {
                try {
                    // Process one file at a time, but in small batches
                    List<Chunk> chunks = chunkService.splitIntoChunks(file);

                    if (!chunks.isEmpty()) {
                        // Process chunks in small batches to avoid OOM
                        for (int i = 0; i < chunks.size(); i += maxChunksPerBatch) {
                            int endIdx = Math.min(i + maxChunksPerBatch, chunks.size());
                            List<Chunk> batchChunks = chunks.subList(i, endIdx);

                            // Generate embeddings for this batch using LangChain4j
                            Map<String, float[]> embeddings = new HashMap<>();
                            for (Chunk chunk : batchChunks) {
                                try {
                                    float[] embedding = embeddingService.generateEmbedding(chunk.getContent());
                                    embeddings.put(chunk.getId(), embedding);
                                } catch (Exception e) {
                                    log.error("Failed to generate embedding for chunk {}: {}",
                                            chunk.getId(), e.getMessage(), e);
                                }
                            }

                            // Store immediately to free memory
                            if (!embeddings.isEmpty()) {
                                vectorDbRepository.addChunks(batchChunks, embeddings);
                                totalChunksCreated += embeddings.size();
                            }
                        }

                        filesProcessed++;
                        log.info("Progress: {}/{} files, {} chunks created",
                                filesProcessed, files.size(), totalChunksCreated);
                    }

                    // Clear the file content from memory
                    file.setContent(null);

                } catch (OutOfMemoryError e) {
                    log.error("Out of memory processing file {}: {}. Skipping this file.",
                            file.getFilePath(), e.getMessage());
                    // Try to recover by triggering GC
                    System.gc();
                } catch (Exception e) {
                    log.error("Failed to process file {}: {}", file.getFilePath(), e.getMessage(), e);
                }
            }

            IndexResponse response = IndexResponse.builder()
                    .status("success")
                    .filesProcessed(filesProcessed)
                    .chunksCreated(totalChunksCreated)
                    .message("Indexing completed successfully")
                    .build();

            log.info("Indexing completed: {} files, {} chunks", filesProcessed, totalChunksCreated);
            return ResponseEntity.ok(response);

        } catch (Exception e) {
            log.error("Error during indexing: {}", e.getMessage(), e);
            IndexResponse response = IndexResponse.builder()
                    .status("error")
                    .filesProcessed(0)
                    .chunksCreated(0)
                    .message("Indexing failed: " + e.getMessage())
                    .build();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> getStatus() {
        // LangChain4j ChromaEmbeddingStore doesn't expose collection existence check directly
        // Return basic status information
        return ResponseEntity.ok(Map.of(
                "status", "active",
                "collectionName", "obsidian-kb",
                "message", "LangChain4j ChromaEmbeddingStore is active"
        ));
    }

    /**
     * Incremental indexing - only process new or modified files
     * Note: This is a simplified implementation that compares file hashes
     */
    @PutMapping("/incremental")
    public ResponseEntity<IncrementalIndexResponse> incrementalIndex(@RequestBody(required = false) IndexRequest request) {
        try {
            log.info("Starting incremental indexing");

            // Handle null request
            if (request == null) {
                request = new IndexRequest(null, false);
            }

            String vaultPath = request.getVaultPath();
            List<MarkdownFile> allFiles = vaultService.loadMarkdownFiles(vaultPath);

            // Get existing file hashes from vector DB by searching
            // Note: This is a simplified approach - in production you'd want a dedicated method
            Map<String, String> existingHashes = getExistingFileHashes();

            List<String> processedFiles = new ArrayList<>();
            int newFiles = 0;
            int modifiedFiles = 0;
            int unchangedFiles = 0;
            int totalChunksCreated = 0;

            for (MarkdownFile file : allFiles) {
                String filePath = file.getFilePath();
                String currentHash = file.getFileHash();
                String existingHash = existingHashes.get(filePath);

                if (existingHash == null) {
                    // New file
                    log.info("New file detected: {}", filePath);
                    processFile(file);
                    totalChunksCreated += processFileAndCount(file);
                    processedFiles.add(filePath);
                    newFiles++;
                } else if (!currentHash.equals(existingHash)) {
                    // Modified file
                    log.info("Modified file detected: {}", filePath);
                    // Delete old chunks for this file
                    vectorDbRepository.clearCollection(); // Simplified: clear all (in production, delete specific file)
                    processFile(file);
                    totalChunksCreated += processFileAndCount(file);
                    processedFiles.add(filePath);
                    modifiedFiles++;
                } else {
                    // Unchanged file
                    unchangedFiles++;
                }
            }

            IncrementalIndexResponse response = IncrementalIndexResponse.builder()
                    .status("success")
                    .totalFiles(allFiles.size())
                    .newFiles(newFiles)
                    .modifiedFiles(modifiedFiles)
                    .deletedFiles(0) // Not implemented yet
                    .unchangedFiles(unchangedFiles)
                    .chunksCreated(totalChunksCreated)
                    .processedFiles(processedFiles)
                    .message(String.format("Incremental indexing completed: %d new, %d modified, %d unchanged",
                            newFiles, modifiedFiles, unchangedFiles))
                    .build();

            log.info("Incremental indexing completed: {} total files, {} processed",
                    allFiles.size(), newFiles + modifiedFiles);

            return ResponseEntity.ok(response);

        } catch (Exception e) {
            log.error("Error during incremental indexing: {}", e.getMessage(), e);
            IncrementalIndexResponse response = IncrementalIndexResponse.builder()
                    .status("error")
                    .message("Incremental indexing failed: " + e.getMessage())
                    .build();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    /**
     * Get existing file hashes from vector database
     * Simplified implementation - returns empty map for now
     */
    private Map<String, String> getExistingFileHashes() {
        // TODO: Implement proper hash retrieval from ChromaDB
        // For now, return empty map to treat all files as new
        return new HashMap<>();
    }

    /**
     * Process a single file and return chunk count
     */
    private int processFileAndCount(MarkdownFile file) {
        try {
            List<Chunk> chunks = chunkService.splitIntoChunks(file);

            if (chunks.isEmpty()) {
                return 0;
            }

            Map<String, float[]> embeddings = new HashMap<>();
            for (Chunk chunk : chunks) {
                float[] embedding = embeddingService.generateEmbedding(chunk.getContent());
                embeddings.put(chunk.getId(), embedding);
            }

            vectorDbRepository.addChunks(chunks, embeddings);
            return chunks.size();

        } catch (Exception e) {
            log.error("Failed to process file {}: {}", file.getFilePath(), e.getMessage());
            return 0;
        }
    }

    private void processFile(MarkdownFile file) {
        // This method is called but actual processing is in processFileAndCount
        // Keeping for backward compatibility
    }
}
