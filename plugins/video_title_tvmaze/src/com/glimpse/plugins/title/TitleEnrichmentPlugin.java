package com.glimpse.plugins.title;

import com.glimpse.plugin.api.MediaEnrichmentPlugin;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Standalone dynamically loaded plugin for cleaning messy video filenames and resolving
 * show titles from TVMaze using the plugin's bundled config.json.
 */
public class TitleEnrichmentPlugin implements MediaEnrichmentPlugin {

    private static final int CONNECT_TIMEOUT_MS = 5_000;
    private static final int READ_TIMEOUT_MS = 5_000;

    private String searchUrl = "";
    private String titleJsonPath = "name";
    private String filenameCleanRegex = "";

    @Override
    public String getId() {
        return "com.glimpse.video.title.tvmaze";
    }

    @Override
    public String getName() {
        return "Clean Video Title (TVMaze)";
    }

    @Override
    public String getVersion() {
        return "2.0.0";
    }

    @Override
    public String getCapability() {
        return "VIDEO_TITLE";
    }

    @Override
    public void initialize(File pluginDir) {
        if (pluginDir == null) return;
        File configFile = new File(pluginDir, "config.json");
        if (!configFile.exists() || !configFile.isFile()) return;
        try {
            String raw = readFileUtf8(configFile);
            JSONObject obj = new JSONObject(raw);
            searchUrl = obj.optString("searchUrl", "").trim();
            titleJsonPath = obj.optString("titleJsonPath", "name").trim();
            filenameCleanRegex = obj.optString("filenameCleanRegex", "").trim();
        } catch (Throwable ignored) {
            searchUrl = "";
        }
    }

    @Override
    public void shutdown() {
        searchUrl = "";
        filenameCleanRegex = "";
    }

    @Override
    public Map<String, String> enrichItem(String itemKey, String fileName, String filePath, String folderName) {
        if (fileName == null || fileName.trim().isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, String> result = new HashMap<>();

        String subtitleLabel = extractEpisodeOrChapterLabel(fileName);
        if (subtitleLabel != null && !subtitleLabel.isEmpty()) {
            result.put("subtitleLabel", subtitleLabel);
        }

        String fetchedTitle = fetchFromEndpoint(fileName);
        if (fetchedTitle != null && !fetchedTitle.isEmpty()) {
            result.put("displayTitle", fetchedTitle);
            return result;
        }

        String localClean = formatCleanLocalTitle(fileName);
        if (localClean != null && !localClean.isEmpty()) {
            result.put("displayTitle", localClean);
        }
        return result;
    }

    @Override
    public Map<Integer, List<Map<String, String>>> groupItems(
            Map<String, String> currentItem,
            List<Map<String, String>> candidates
    ) {
        return Collections.emptyMap();
    }

    private String fetchFromEndpoint(String fileName) {
        if (searchUrl == null || searchUrl.isEmpty()) return null;
        List<String> candidates = buildQueryCandidates(fileName, filenameCleanRegex);
        for (String query : candidates) {
            HttpURLConnection conn = null;
            try {
                String encoded = URLEncoder.encode(query, "UTF-8");
                String endpoint = searchUrl.replace("{query}", encoded);
                conn = (HttpURLConnection) new URL(endpoint).openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
                conn.setReadTimeout(READ_TIMEOUT_MS);
                conn.setRequestProperty("Accept", "application/json");
                int code = conn.getResponseCode();
                if (code >= 200 && code <= 299) {
                    String body = readStreamUtf8(conn);
                    String parsed = extractJsonString(body, titleJsonPath);
                    if (parsed != null && !parsed.trim().isEmpty()) {
                        return parsed.trim();
                    }
                }
            } catch (Throwable ignored) {
                // Fail silently on offline / timeout / 404 / parse errors
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        }
        return null;
    }

    public static String formatCleanLocalTitle(String rawFileName) {
        String withoutExt = stripExtension(rawFileName);
        String cleaned = withoutExt
                .split("\\|", 2)[0]
                .split("\uFF5C", 2)[0]
                .replaceAll("\\[[^\\]]*]", " ")
                .replaceAll("(?i)\\b(?:480p|720p|1080p|1440p|2160p|4k|8k|hdr|hdr10|hevc|x264|x265|av1|vp9|bluray|webrip|web-dl|hdrip)\\b", " ")
                .replace('.', ' ')
                .replace('_', ' ')
                .replace('\uFF1A', ':')
                .replaceAll("\\s*:\\s*", " : ")
                .replaceAll("\\s+", " ")
                .trim();
        while (cleaned.endsWith(":") || cleaned.endsWith("-") || cleaned.endsWith(" ")) {
            cleaned = cleaned.substring(0, cleaned.length() - 1).trim();
        }
        return cleaned.isEmpty() ? null : cleaned;
    }

    public static String extractEpisodeOrChapterLabel(String rawFileName) {
        String withoutExt = stripExtension(rawFileName)
                .split("\\|", 2)[0]
                .split("\uFF5C", 2)[0];

        Matcher se = Pattern.compile("(?i)\\bS(\\d{1,2})[._\\s-]*E(\\d{1,3})\\b").matcher(withoutExt);
        if (se.find()) {
            int s = parseIntSafe(se.group(1), 1);
            int e = parseIntSafe(se.group(2), 1);
            return "Season " + s + " \u2022 Episode " + e;
        }

        Matcher ch = Pattern.compile("(?i)\\b(chapter|ch|episode|ep|part)[._\\s-]*(\\d{1,3})\\b").matcher(withoutExt);
        if (ch.find()) {
            String kind = ch.group(1).toLowerCase(Locale.US);
            String label;
            if ("chapter".equals(kind) || "ch".equals(kind)) {
                label = "Chapter";
            } else if ("episode".equals(kind) || "ep".equals(kind)) {
                label = "Episode";
            } else {
                label = "Part";
            }
            int num = parseIntSafe(ch.group(2), 1);
            return label + " " + num;
        }
        return null;
    }

    private List<String> buildQueryCandidates(String rawFileName, String regexPattern) {
        String base = cleanFilenameQuery(rawFileName, regexPattern);
        if (base.isEmpty()) return Collections.emptyList();
        LinkedHashSet<String> results = new LinkedHashSet<>();
        results.add(base);

        String beforeChapterOrColon = stripExtension(rawFileName)
                .replaceAll("(?i)\\b(?:chapter|part|ep|episode|vol|volume)\\s*\\d+.*$", "")
                .split(":", 2)[0]
                .split("\\|", 2)[0]
                .replace('.', ' ')
                .replace('_', ' ')
                .replace('-', ' ')
                .replaceAll("\\s+", " ")
                .trim();

        if (!beforeChapterOrColon.isEmpty()) {
            results.add(beforeChapterOrColon);
            String[] rawWords = beforeChapterOrColon.split(" ");
            List<String> words = new ArrayList<>();
            for (String w : rawWords) {
                if (w.length() >= 2) words.add(w);
            }
            if (words.size() >= 2) {
                results.add(words.get(words.size() - 2) + " " + words.get(words.size() - 1));
                results.add(words.get(words.size() - 1));
            }
        }
        return new ArrayList<>(results);
    }

    private String cleanFilenameQuery(String rawFileName, String regexPattern) {
        String withoutExt = stripExtension(rawFileName);
        String extracted = withoutExt;
        if (regexPattern != null && !regexPattern.isEmpty()) {
            try {
                Matcher m = Pattern.compile(regexPattern, Pattern.CASE_INSENSITIVE).matcher(withoutExt);
                if (m.find() && m.groupCount() >= 1) {
                    String g1 = m.group(1);
                    if (g1 != null && !g1.trim().isEmpty()) {
                        extracted = g1;
                    }
                }
            } catch (Throwable ignored) {
                extracted = withoutExt;
            }
        }
        return extracted
                .replace('.', ' ')
                .replace('_', ' ')
                .replace('-', ' ')
                .replaceAll("\\s+", " ")
                .trim();
    }

    private static String extractJsonString(String jsonBody, String jsonPath) {
        if (jsonBody == null || jsonPath == null || jsonPath.trim().isEmpty()) return null;
        try {
            String[] parts = jsonPath.split("\\.");
            Object current = new JSONObject(jsonBody);
            for (int i = 0; i < parts.length - 1; i++) {
                String p = parts[i].trim();
                if (p.isEmpty()) continue;
                if (current instanceof JSONObject) {
                    current = ((JSONObject) current).opt(p);
                } else {
                    return null;
                }
            }
            String last = parts[parts.length - 1].trim();
            if (current instanceof JSONObject) {
                String val = ((JSONObject) current).optString(last, "");
                return val.isEmpty() ? null : val;
            }
        } catch (Throwable ignored) {
            return null;
        }
        return null;
    }

    private static String stripExtension(String name) {
        int idx = name.lastIndexOf('.');
        return idx > 0 ? name.substring(0, idx) : name;
    }

    private static int parseIntSafe(String raw, int fallback) {
        try {
            return Integer.parseInt(raw);
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static String readFileUtf8(File file) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append('\n');
            }
        }
        return sb.toString();
    }

    private static String readStreamUtf8(HttpURLConnection conn) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line);
            }
        }
        return sb.toString();
    }
}
