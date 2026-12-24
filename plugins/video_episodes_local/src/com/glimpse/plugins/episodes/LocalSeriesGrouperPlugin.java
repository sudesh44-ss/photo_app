package com.glimpse.plugins.episodes;

import com.glimpse.plugin.api.MediaEnrichmentPlugin;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Standalone dynamically loaded plugin for strictly local-only Season & Episode grouping.
 */
public class LocalSeriesGrouperPlugin implements MediaEnrichmentPlugin {

    private boolean groupByFolderFallback = true;
    private boolean hideMissingEpisodes = true;
    private boolean naturalSort = true;
    private int defaultSeasonNumber = 1;
    private List<Pattern> seasonRegexes = new ArrayList<>();
    private List<Pattern> episodeRegexes = new ArrayList<>();

    @Override
    public String getId() {
        return "com.glimpse.video.episodes.local";
    }

    @Override
    public String getName() {
        return "Local Seasons & Episodes List";
    }

    @Override
    public String getVersion() {
        return "2.0.0";
    }

    @Override
    public String getCapability() {
        return "VIDEO_EPISODES";
    }

    @Override
    public void initialize(File pluginDir) {
        seasonRegexes = new ArrayList<>();
        episodeRegexes = new ArrayList<>();
        List<String> epPatterns = new ArrayList<>();
        epPatterns.add("^(.*?)[._ \\-\u2013\u2014:]+(?:[Cc]hapter|[Cc]h)[._ \\-]*(\\d{1,3})");
        epPatterns.add("^(.*?)[._ \\-\u2013\u2014:]+(?:[Ee]p|[Ee]pisode|[Pp]art)[._ \\-]*(\\d{1,3})");

        if (pluginDir != null) {
            File configFile = new File(pluginDir, "config.json");
            if (configFile.exists() && configFile.isFile()) {
                try {
                    String raw = readFileUtf8(configFile);
                    JSONObject obj = new JSONObject(raw);
                    groupByFolderFallback = obj.optBoolean("groupByFolderFallback", true);
                    hideMissingEpisodes = obj.optBoolean("hideMissingEpisodes", true);
                    naturalSort = obj.optBoolean("naturalSort", true);
                    defaultSeasonNumber = Math.max(1, obj.optInt("defaultSeasonNumber", 1));

                    JSONArray sArr = obj.optJSONArray("seasonEpisodeRegexes");
                    if (sArr != null) {
                        for (int i = 0; i < sArr.length(); i++) {
                            String p = sArr.optString(i, "").trim();
                            if (!p.isEmpty()) compileInto(seasonRegexes, p);
                        }
                    }

                    JSONArray eArr = obj.optJSONArray("episodeOnlyRegexes");
                    if (eArr != null) {
                        for (int i = 0; i < eArr.length(); i++) {
                            String p = eArr.optString(i, "").trim();
                            if (!p.isEmpty() && !epPatterns.contains(p)) {
                                epPatterns.add(p);
                            }
                        }
                    }
                } catch (Throwable ignored) {
                    // Keep built-in defaults
                }
            }
        }
        for (String p : epPatterns) {
            compileInto(episodeRegexes, p);
        }
    }

    @Override
    public void shutdown() {
        seasonRegexes.clear();
        episodeRegexes.clear();
    }

    @Override
    public Map<String, String> enrichItem(String itemKey, String fileName, String filePath, String folderName) {
        return Collections.emptyMap();
    }

    @Override
    public Map<Integer, List<Map<String, String>>> groupItems(
            Map<String, String> currentItem,
            List<Map<String, String>> candidates
    ) {
        if (currentItem == null || candidates == null || candidates.isEmpty()) {
            return Collections.emptyMap();
        }
        ParsedMeta currentMeta = parseMeta(currentItem);
        if (currentMeta == null) return Collections.emptyMap();

        Set<String> seenIds = new LinkedHashSet<>();
        List<MatchedEntry> matched = new ArrayList<>();
        for (Map<String, String> item : candidates) {
            if (item == null) continue;
            String id = safe(item.get("id"));
            if (id.isEmpty() || !seenIds.add(id)) continue;
            String filePath = safe(item.get("filePath"));
            if (!filePath.isEmpty() && !new File(filePath).exists()) continue;
            ParsedMeta meta = parseMeta(item);
            if (meta != null && meta.seriesKey.equals(currentMeta.seriesKey)) {
                matched.add(new MatchedEntry(id, safe(item.get("fileName")), meta));
            }
        }
        if (matched.isEmpty()) return Collections.emptyMap();

        TreeMap<Integer, List<MatchedEntry>> bySeason = new TreeMap<>();
        for (MatchedEntry entry : matched) {
            List<MatchedEntry> list = bySeason.get(entry.meta.seasonNumber);
            if (list == null) {
                list = new ArrayList<>();
                bySeason.put(entry.meta.seasonNumber, list);
            }
            list.add(entry);
        }

        Map<Integer, List<Map<String, String>>> result = new LinkedHashMap<>();
        for (Map.Entry<Integer, List<MatchedEntry>> entry : bySeason.entrySet()) {
            int seasonNum = entry.getKey();
            List<MatchedEntry> list = entry.getValue();
            if (hideMissingEpisodes && list.isEmpty()) continue;
            Collections.sort(list, new Comparator<MatchedEntry>() {
                @Override
                public int compare(MatchedEntry a, MatchedEntry b) {
                    int epA = a.meta.episodeNumber != null ? a.meta.episodeNumber : Integer.MAX_VALUE;
                    int epB = b.meta.episodeNumber != null ? b.meta.episodeNumber : Integer.MAX_VALUE;
                    if (epA != epB) return Integer.compare(epA, epB);
                    if (naturalSort) return compareNatural(a.fileName, b.fileName);
                    return a.fileName.compareToIgnoreCase(b.fileName);
                }
            });

            List<Map<String, String>> outList = new ArrayList<>(list.size());
            for (int i = 0; i < list.size(); i++) {
                MatchedEntry me = list.get(i);
                int epNum = me.meta.episodeNumber != null ? me.meta.episodeNumber : (i + 1);
                Map<String, String> out = new HashMap<>();
                out.put("id", me.id);
                out.put("sectionIndex", String.valueOf(seasonNum));
                out.put("itemIndex", String.valueOf(epNum));
                out.put("displayTitle", me.meta.displayTitle);
                outList.add(out);
            }
            result.put(seasonNum, outList);
        }
        return result;
    }

    private ParsedMeta parseMeta(Map<String, String> item) {
        String fileName = safe(item.get("fileName"));
        if (fileName.isEmpty()) return null;
        String stripped = stripExtension(fileName);
        String normalized = stripped
                .split("\\|", 2)[0]
                .split("\uFF5C", 2)[0]
                .replace('\uFF1A', ':')
                .trim();
        String baseName = normalized.isEmpty() ? stripped : normalized;

        for (Pattern p : seasonRegexes) {
            Matcher m = p.matcher(baseName);
            if (!m.find() || m.groupCount() < 3) continue;
            String prefix = normalizeKey(safe(m.group(1)));
            Integer season = parseIntOrNull(m.group(2));
            Integer episode = parseIntOrNull(m.group(3));
            if (!prefix.isEmpty() && season != null && episode != null) {
                return new ParsedMeta(
                        "series:" + prefix,
                        Math.max(1, season),
                        Math.max(1, episode),
                        cleanTitle(baseName)
                );
            }
        }

        for (Pattern p : episodeRegexes) {
            Matcher m = p.matcher(baseName);
            if (!m.find() || m.groupCount() < 2) continue;
            String prefix = normalizeKey(safe(m.group(1)));
            Integer episode = parseIntOrNull(m.group(2));
            if (!prefix.isEmpty() && episode != null) {
                return new ParsedMeta(
                        "series:" + prefix,
                        defaultSeasonNumber,
                        Math.max(1, episode),
                        cleanTitle(baseName)
                );
            }
        }

        if (groupByFolderFallback) {
            String path = safe(item.get("filePath")).replace('\\', '/');
            int slash = path.lastIndexOf('/');
            String folder = slash >= 0 ? path.substring(0, slash).toLowerCase(Locale.US) : "";
            if (folder.isEmpty()) {
                folder = safe(item.get("folderName")).toLowerCase(Locale.US);
            }
            if (!folder.isEmpty()) {
                return new ParsedMeta(
                        "folder:" + folder,
                        defaultSeasonNumber,
                        null,
                        cleanTitle(baseName)
                );
            }
        }
        return null;
    }

    private static void compileInto(List<Pattern> target, String regex) {
        try {
            target.add(Pattern.compile(regex, Pattern.CASE_INSENSITIVE));
        } catch (Throwable ignored) {
            // Skip invalid regex
        }
    }

    private static String normalizeKey(String raw) {
        return raw.replace('.', ' ')
                .replace('_', ' ')
                .replace('-', ' ')
                .replaceAll("\\s+", " ")
                .trim()
                .toLowerCase(Locale.US);
    }

    private static String cleanTitle(String baseName) {
        String c = baseName.replace('.', ' ')
                .replace('_', ' ')
                .replaceAll("\\s+", " ")
                .trim();
        return c.isEmpty() ? baseName : c;
    }

    private static int compareNatural(String a, String b) {
        Pattern tokenPattern = Pattern.compile("(\\d+|\\D+)");
        List<String> ta = tokens(tokenPattern, a.toLowerCase(Locale.US));
        List<String> tb = tokens(tokenPattern, b.toLowerCase(Locale.US));
        int min = Math.min(ta.size(), tb.size());
        for (int i = 0; i < min; i++) {
            String sa = ta.get(i);
            String sb = tb.get(i);
            if (sa.equals(sb)) continue;
            Long na = parseLongOrNull(sa);
            Long nb = parseLongOrNull(sb);
            if (na != null && nb != null) {
                return Long.compare(na, nb);
            }
            return sa.compareTo(sb);
        }
        return Integer.compare(ta.size(), tb.size());
    }

    private static List<String> tokens(Pattern p, String s) {
        List<String> out = new ArrayList<>();
        Matcher m = p.matcher(s);
        while (m.find()) out.add(m.group());
        return out;
    }

    private static String stripExtension(String name) {
        int idx = name.lastIndexOf('.');
        return idx > 0 ? name.substring(0, idx) : name;
    }

    private static String safe(String s) {
        return s == null ? "" : s.trim();
    }

    private static Integer parseIntOrNull(String raw) {
        try {
            return raw == null ? null : Integer.parseInt(raw.trim());
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Long parseLongOrNull(String raw) {
        try {
            return raw == null ? null : Long.parseLong(raw.trim());
        } catch (Throwable ignored) {
            return null;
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

    private static final class ParsedMeta {
        final String seriesKey;
        final int seasonNumber;
        final Integer episodeNumber;
        final String displayTitle;

        ParsedMeta(String seriesKey, int seasonNumber, Integer episodeNumber, String displayTitle) {
            this.seriesKey = seriesKey;
            this.seasonNumber = seasonNumber;
            this.episodeNumber = episodeNumber;
            this.displayTitle = displayTitle;
        }
    }

    private static final class MatchedEntry {
        final String id;
        final String fileName;
        final ParsedMeta meta;

        MatchedEntry(String id, String fileName, ParsedMeta meta) {
            this.id = id;
            this.fileName = fileName;
            this.meta = meta;
        }
    }
}
