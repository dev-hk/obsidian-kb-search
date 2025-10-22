package org.example.obsidiankbsearch.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Response model for incremental indexing operation
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IncrementalIndexResponse {

    /**
     * Status of the operation
     */
    private String status;

    /**
     * Total files scanned in vault
     */
    private int totalFiles;

    /**
     * Number of new files added
     */
    private int newFiles;

    /**
     * Number of modified files reindexed
     */
    private int modifiedFiles;

    /**
     * Number of deleted files removed
     */
    private int deletedFiles;

    /**
     * Number of unchanged files skipped
     */
    private int unchangedFiles;

    /**
     * Total chunks created for new/modified files
     */
    private int chunksCreated;

    /**
     * List of files that were processed (new or modified)
     */
    private List<String> processedFiles;

    /**
     * Response message
     */
    private String message;
}
