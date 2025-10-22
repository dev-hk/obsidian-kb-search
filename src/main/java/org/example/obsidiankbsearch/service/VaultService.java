package org.example.obsidiankbsearch.service;

import io.micrometer.common.util.StringUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.obsidiankbsearch.config.AppConfig;
import org.example.obsidiankbsearch.model.MarkdownFile;
import org.jetbrains.annotations.NotNull;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class VaultService {

    private final AppConfig appConfig;

    public List<MarkdownFile> loadAllMarkdownFiles() throws IOException {
        String vaultPath = appConfig.getVault().getPath();
        return loadMarkdownFiles(vaultPath);
    }

    public List<MarkdownFile> loadMarkdownFiles(String vaultPath) throws IOException {
        if (StringUtils.isEmpty(vaultPath)) {
            throw new IllegalStateException("Obsidian vault path is not configured. Please set obsidian.vault.path in application.properties");
        }

        Path vaultDir = Paths.get(vaultPath);

        if (!Files.exists(vaultDir) || !Files.isDirectory(vaultDir)) {
            throw new IllegalArgumentException("Invalid vault path: " + vaultPath);
        }

        List<MarkdownFile> markdownFiles = new ArrayList<>();

        Files.walkFileTree(vaultDir, new SimpleFileVisitor<>() {
            @Override
            public @NotNull FileVisitResult visitFile(@NotNull Path file, @NotNull BasicFileAttributes attrs) {
                if (file.toString().endsWith(".md")) {
                    try {
                        MarkdownFile mdFile = parseMarkdownFile(file);
                        markdownFiles.add(mdFile);
                        log.debug("Loaded: {}", file.getFileName());
                    } catch (Exception e) {
                        log.error("Failed to parse file: {}", file, e);
                    }
                }
                return FileVisitResult.CONTINUE;
            }
        });

        log.info("Loaded {} markdown files from vault", markdownFiles.size());
        return markdownFiles;
    }

    private MarkdownFile parseMarkdownFile(Path filePath) throws IOException {
        String rawContent = Files.readString(filePath);

        // Extract text content (excluding code blocks and front matter)
        String content = extractTextContent(rawContent);

        LocalDateTime lastModified = LocalDateTime.ofInstant(
                Files.getLastModifiedTime(filePath).toInstant(),
                ZoneId.systemDefault()
        );

        return MarkdownFile.builder()
                .filePath(filePath.toString())
                .fileName(filePath.getFileName().toString())
                .content(content)
                .frontMatter(null)
                .lastModified(lastModified)
                .fileHash(calculateFileHash(rawContent))
                .build();
    }

    private String extractTextContent(String rawContent) {
        StringBuilder textContent = new StringBuilder();
        String[] lines = rawContent.split("\n");
        boolean inCodeBlock = false;
        boolean inFrontMatter = false;
        int lineNum = 0;

        for (String line : lines) {
            lineNum++;

            // Skip front matter
            if (lineNum == 1 && line.trim().equals("---")) {
                inFrontMatter = true;
                continue;
            }

            if (inFrontMatter) {
                if (line.trim().equals("---")) {
                    inFrontMatter = false;
                }
                continue;
            }

            // Skip code blocks
            if (line.trim().startsWith("```")) {
                inCodeBlock = !inCodeBlock;
                continue;
            }

            // Skip Markdown table separator lines (e.g., "|---|---|")
            if (line.trim().matches("^\\|[\\s\\-\\|:]+\\|$")) {
                continue;
            }

            // Skip lines that are only table separators or whitespace
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.matches("^[\\|\\s]+$")) {
                continue;
            }

            if (!inCodeBlock) {
                textContent.append(line).append("\n");
            }
        }

        return textContent.toString().trim();
    }

    /**
     * Extract tags from markdown content
     * Supports both inline tags (#tag) and frontmatter tags
     *
     * @param content the markdown content
     * @param frontMatter the frontmatter metadata
     * @return set of extracted tags
     */
    public Set<String> extractTags(String content, Map<String, Object> frontMatter) {
        Set<String> tags = new HashSet<>();

        // Extract from frontmatter
        if (frontMatter != null && frontMatter.containsKey("tags")) {
            Object tagsObj = frontMatter.get("tags");
            if (tagsObj instanceof List) {
                @SuppressWarnings("unchecked")
                List<String> tagsList = (List<String>) tagsObj;
                tags.addAll(tagsList);
            } else if (tagsObj instanceof String tagsStr) {
                // Handle comma-separated tags
                Arrays.stream(tagsStr.split(","))
                        .map(String::trim)
                        .filter(tag -> !tag.isEmpty())
                        .forEach(tags::add);
            }
        }

        // Extract inline tags (#tag format)
        // Pattern: #word (including Japanese, alphanumeric, hyphen, underscore)
        Pattern tagPattern = Pattern.compile("#([\\p{L}\\p{N}_-]+)");
        Matcher matcher = tagPattern.matcher(content);

        while (matcher.find()) {
            String tag = matcher.group(1);
            tags.add(tag);
        }

        log.debug("Extracted {} tags: {}", tags.size(), tags);
        return tags;
    }

    /**
     * Calculate SHA-256 hash of file content for change detection
     *
     * @param content the file content
     * @return SHA-256 hash as hex string
     */
    public String calculateFileHash(String content) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(content.getBytes(java.nio.charset.StandardCharsets.UTF_8));

            // Convert to hex string
            StringBuilder hexString = new StringBuilder();
            for (byte b : hash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) {
                    hexString.append('0');
                }
                hexString.append(hex);
            }
            return hexString.toString();
        } catch (NoSuchAlgorithmException e) {
            log.error("SHA-256 algorithm not available", e);
            throw new RuntimeException("Failed to calculate file hash", e);
        }
    }
}
