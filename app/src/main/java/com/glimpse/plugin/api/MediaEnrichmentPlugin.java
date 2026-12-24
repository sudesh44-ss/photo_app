package com.glimpse.plugin.api;

import java.util.List;
import java.util.Map;

/**
 * Generic interface for dynamically enriching media items with display strings and grouped metadata.
 * Contains zero feature-specific URLs, regexes, or provider references.
 */
public interface MediaEnrichmentPlugin extends GlimpsePlugin {
    /**
     * Returns optional cleaned/enriched metadata for a single media item.
     * Neutral keys supported (all optional):
     * - "displayTitle": String
     * - "subtitleLabel": String
     */
    Map<String, String> enrichItem(String itemKey, String fileName, String filePath, String folderName);

    /**
     * Groups related items from a candidate pool into ordered sections.
     * Input maps contain: "id", "fileName", "filePath", "folderName".
     * Returns sectionIndex -> ordered list of maps containing:
     * "id", "sectionIndex", "itemIndex", "displayTitle".
     */
    Map<Integer, List<Map<String, String>>> groupItems(
            Map<String, String> currentItem,
            List<Map<String, String>> candidates
    );
}
