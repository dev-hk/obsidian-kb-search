package org.example.obsidiankbsearch.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.obsidiankbsearch.config.ChunkingConfig;
import org.example.obsidiankbsearch.model.Chunk;
import org.example.obsidiankbsearch.model.MarkdownFile;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChunkService {

    private final ChunkingConfig chunkingConfig;
    private final VaultService vaultService;

    public List<Chunk> splitIntoChunks(MarkdownFile file) {
        String content = file.getContent();

        if (content == null || content.isEmpty()) {
            log.warn("Empty content for file: {}", file.getFilePath());
            return new ArrayList<>(0);
        }

        // Extract tags from the entire file
        Set<String> fileTags = vaultService.extractTags(content, file.getFrontMatter());

        // Estimate number of chunks to avoid ArrayList resizing
        int estimatedChunks = Math.max(1, content.length() / chunkingConfig.getSize() + 1);
        // Cap at 100 to avoid huge allocations
        estimatedChunks = Math.min(estimatedChunks, 100);
        List<Chunk> chunks = new ArrayList<>(estimatedChunks);

        int index = 0;
        int start = 0;
        int contentLength = content.length();

        // Limit maximum chunks to prevent OOM
        int maxChunks = 200;

        log.debug("Processing file {} with {} characters, estimated {} chunks",
                file.getFileName(), contentLength, estimatedChunks);

        while (index < maxChunks) {
            int end = Math.min(start + chunkingConfig.getSize(), contentLength);

            // Try to split at paragraph boundary if not at the end
            if (end < contentLength) {
                int lastNewline = content.lastIndexOf("\n\n", end);
                if (lastNewline > start) {
                    end = lastNewline;
                } else {
                    // Try single newline
                    lastNewline = content.lastIndexOf("\n", end);
                    if (lastNewline > start) {
                        end = lastNewline;
                    }
                }
            }

            String chunkContent = content.substring(start, end).trim();

            // Skip chunks that are too short (less than 50 characters) or only contain special characters
            // Minimum 50 chars ensures meaningful context for semantic search
            if (chunkContent.length() >= 50 && !chunkContent.matches("^[\\s|\\-)(\\[\\]]+$")) {
                // Use minimal metadata to reduce memory usage
                Map<String, Object> metadata = new HashMap<>(4);
                metadata.put("fileName", file.getFileName());
                metadata.put("chunkIndex", index);
                metadata.put("lastModified", file.getLastModified().toString());

                Chunk chunk = Chunk.builder()
                        .id(UUID.randomUUID().toString())
                        .filePath(file.getFilePath())
                        .content(chunkContent)
                        .metadata(metadata)
                        .createdAt(LocalDateTime.now())
                        .chunkIndex(index)
                        .tags(fileTags)
                        .fileHash(file.getFileHash())
                        .build();

                chunks.add(chunk);
                index++;
            }

            // Move start position with overlap
            int newStart = end - chunkingConfig.getOverlap();

            // Ensure we're making progress (moving forward)
            if (newStart <= start) {
                // If we're not moving forward, skip ahead
                newStart = start + Math.max(1, (end - start) / 2);
            }

            start = newStart;

            // Break if we've reached the end
            if (start >= contentLength) {
                break;
            }
        }

        if (index >= maxChunks) {
            log.warn("File {} exceeded maximum chunk limit of {}. Truncating.", file.getFileName(), maxChunks);
        }

        log.debug("Split file {} into {} chunks", file.getFilePath(), chunks.size());
        return chunks;
    }
}
