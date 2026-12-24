package com.glimpse.plugin.api;

import java.io.File;

/**
 * Minimal, feature-agnostic plugin contract implemented by dynamically loaded `.dex` plugins.
 */
public interface GlimpsePlugin {
    String getId();
    String getName();
    String getVersion();
    String getCapability();
    void initialize(File pluginDir);
    void shutdown();
}
