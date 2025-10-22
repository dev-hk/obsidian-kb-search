package org.example.obsidiankbsearch.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class IndexRequest {

    private String vaultPath;
    private boolean forceReindex;
}
