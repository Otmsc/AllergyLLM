package com.allergyllm.platform.rag.document;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 按行/句分段，块大小约 450 字，相邻块保留 80 字重叠，保证跨段语义连续。
 */
@Component
public class DocumentChunker {

    private static final int MIN_CHUNK_CHARS = 30;

    public List<String> chunk(String text, int maxChars, int overlap) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        int size = Math.max(120, maxChars);
        int overlapChars = Math.max(0, Math.min(overlap, size / 3));
        List<String> segments = splitLongParagraphs(text, size);
        List<String> chunks = new ArrayList<>();
        StringBuilder current = new StringBuilder();

        for (String segment : segments) {
            if (current.isEmpty()) {
                current.append(segment);
                continue;
            }
            if (current.length() + 1 + segment.length() <= size) {
                current.append('\n').append(segment);
                continue;
            }
            chunks.add(current.toString().trim());
            String prefix = tail(current.toString(), overlapChars);
            current = new StringBuilder(prefix);
            if (!prefix.isEmpty()) {
                current.append('\n');
            }
            current.append(segment);
        }
        if (!current.isEmpty()) {
            chunks.add(current.toString().trim());
        }

        List<String> merged = new ArrayList<>();
        for (String chunk : chunks) {
            if (chunk.isBlank()) {
                continue;
            }
            if (!merged.isEmpty() && chunk.length() < MIN_CHUNK_CHARS
                    && merged.get(merged.size() - 1).length() + chunk.length() <= size + overlapChars) {
                int last = merged.size() - 1;
                merged.set(last, merged.get(last) + "\n" + chunk);
            } else {
                merged.add(chunk);
            }
        }
        return merged;
    }

    private List<String> splitLongParagraphs(String text, int size) {
        List<String> segments = new ArrayList<>();
        for (String line : text.split("\\n")) {
            String value = line.trim();
            if (value.isEmpty()) {
                continue;
            }
            if (value.length() <= size) {
                segments.add(value);
            } else {
                segments.addAll(splitBySentence(value, size));
            }
        }
        return segments;
    }

    private List<String> splitBySentence(String text, int size) {
        List<String> pieces = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String sentence : text.split("(?<=[。！？!?；;])")) {
            if (sentence.isBlank()) {
                continue;
            }
            if (sentence.length() > size) {
                if (!current.isEmpty()) {
                    pieces.add(current.toString());
                    current.setLength(0);
                }
                pieces.addAll(hardSplit(sentence, size));
                continue;
            }
            if (current.length() + sentence.length() > size) {
                pieces.add(current.toString());
                current.setLength(0);
            }
            current.append(sentence);
        }
        if (!current.isEmpty()) {
            pieces.add(current.toString());
        }
        return pieces;
    }

    private List<String> hardSplit(String text, int size) {
        List<String> pieces = new ArrayList<>();
        for (int from = 0; from < text.length(); from += size) {
            pieces.add(text.substring(from, Math.min(text.length(), from + size)));
        }
        return pieces;
    }

    private String tail(String text, int length) {
        if (length <= 0 || text.isEmpty()) {
            return "";
        }
        int from = Math.max(0, text.length() - length);
        String tail = text.substring(from).trim();
        int firstBreak = tail.indexOf('\n');
        if (firstBreak >= 0 && firstBreak + 1 < tail.length()) {
            tail = tail.substring(firstBreak + 1).trim();
        }
        return tail;
    }
}
