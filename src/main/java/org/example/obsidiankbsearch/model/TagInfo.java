package org.example.obsidiankbsearch.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Information about a tag in the knowledge base
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TagInfo {

    /**
     * The tag name
     */
    private String tag;

    /**
     * Number of chunks containing this tag
     */
    private Integer count;
}
