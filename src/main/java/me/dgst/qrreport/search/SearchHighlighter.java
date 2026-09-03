package me.dgst.qrreport.search;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public final class SearchHighlighter {

    private SearchHighlighter() {
    }

    public static String highlight(String text, String query) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        if (query == null || query.isBlank()) {
            return escape(text);
        }
        List<int[]> ranges = matchRanges(text, query.trim());
        if (ranges.isEmpty()) {
            return escape(text);
        }
        StringBuilder html = new StringBuilder();
        int cursor = 0;
        for (int[] range : ranges) {
            if (cursor < range[0]) {
                html.append(escape(text.substring(cursor, range[0])));
            }
            html.append("<mark>").append(escape(text.substring(range[0], range[1]))).append("</mark>");
            cursor = range[1];
        }
        if (cursor < text.length()) {
            html.append(escape(text.substring(cursor)));
        }
        return html.toString();
    }

    public static boolean matches(String phrase, String query) {
        if (phrase == null || phrase.isBlank() || query == null || query.isBlank()) {
            return false;
        }
        String haystack = phrase.toLowerCase(Locale.ROOT);
        for (String token : tokens(query)) {
            if (!haystack.contains(token)) {
                return false;
            }
        }
        return true;
    }

    private static List<String> tokens(String query) {
        List<String> tokens = new ArrayList<>();
        for (String part : query.trim().toLowerCase(Locale.ROOT).split("\\s+")) {
            if (!part.isEmpty()) {
                tokens.add(part);
            }
        }
        return tokens;
    }

    private static List<int[]> matchRanges(String text, String query) {
        String lower = text.toLowerCase(Locale.ROOT);
        List<int[]> found = new ArrayList<>();
        for (String token : tokens(query)) {
            addOccurrences(found, lower, token);
        }
        found.sort(Comparator.comparingInt(range -> range[0]));
        return merge(found);
    }

    private static void addOccurrences(List<int[]> found, String lower, String needle) {
        if (needle.isEmpty()) {
            return;
        }
        int from = 0;
        while (from <= lower.length() - needle.length()) {
            int index = lower.indexOf(needle, from);
            if (index < 0) {
                return;
            }
            found.add(new int[] {index, index + needle.length()});
            from = index + needle.length();
        }
    }

    private static List<int[]> merge(List<int[]> ranges) {
        if (ranges.isEmpty()) {
            return List.of();
        }
        List<int[]> merged = new ArrayList<>();
        int[] current = ranges.get(0);
        for (int i = 1; i < ranges.size(); i++) {
            int[] next = ranges.get(i);
            if (next[0] <= current[1]) {
                current[1] = Math.max(current[1], next[1]);
            } else {
                merged.add(current);
                current = next;
            }
        }
        merged.add(current);
        return merged;
    }

    private static String escape(String value) {
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}
