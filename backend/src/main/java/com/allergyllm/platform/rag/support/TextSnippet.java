package com.allergyllm.platform.rag.support;

import java.util.List;

public final class TextSnippet {

    private TextSnippet() {
    }

    public static String of(String content, List<String> keywords, int maxLength) {
        if (content == null) {
            return "";
        }
        String text = content.replaceAll("\\s+", " ").trim();
        if (text.length() <= maxLength) {
            return text;
        }
        int start = -1;
        if (keywords != null) {
            for (String keyword : keywords) {
                if (keyword == null || keyword.length() < 2) {
                    continue;
                }
                int index = text.indexOf(keyword);
                if (index >= 0 && (start < 0 || index < start)) {
                    start = index;
                }
            }
        }
        if (start < 0) {
            return text.substring(0, maxLength) + "…";
        }
        int from = Math.max(0, start - maxLength / 3);
        int to = Math.min(text.length(), from + maxLength);
        return (from > 0 ? "…" : "") + text.substring(from, to) + (to < text.length() ? "…" : "");
    }
}
