package org.example.obsidiankbsearch.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SearchResultItem {

    private String id;
    private String content;
    private double distance;
    private Map<String, String> metadata;
}
