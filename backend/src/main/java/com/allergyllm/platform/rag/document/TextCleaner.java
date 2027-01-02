package com.allergyllm.platform.rag.document;

import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

@Component
public class TextCleaner {

    private static final Pattern CONTROL = Pattern.compile("[\\p{Cntrl}&&[^\\n\\t]]");
    private static final Pattern ZERO_WIDTH = Pattern.compile("[\\u200B-\\u200F\\uFEFF]");
    private static final Pattern INLINE_SPACE = Pattern.compile("[\\t\\x0B\\f\\r ]+");
    private static final Pattern PAGE_NUMBER = Pattern.compile("^[-—]?\\s*\\d{1,4}\\s*[-—]?$");
    private static final Pattern MULTI_BLANK = Pattern.compile("\\n{3,}");

    public String clean(String raw) {
        if (raw == null) {
            return "";
        }
        String text = Normalizer.normalize(raw, Normalizer.Form.NFKC)
                .replace("\r\n", "\n")
                .replace('\r', '\n');
        text = ZERO_WIDTH.matcher(text).replaceAll("");
        text = CONTROL.matcher(text).replaceAll(" ");

        List<String> lines = new ArrayList<>();
        for (String rawLine : text.split("\\n", -1)) {
            String line = INLINE_SPACE.matcher(rawLine).replaceAll(" ").trim();
            if (line.isEmpty() || PAGE_NUMBER.matcher(line).matches()) {
                continue;
            }
            lines.add(line);
        }
        lines = dropRepeatedShortLines(lines);
        lines = dedupeAdjacent(lines);

        String joined = String.join("\n", lines);
        joined = MULTI_BLANK.matcher(joined).replaceAll("\n\n");
        return joined.trim();
    }

    private List<String> dropRepeatedShortLines(List<String> lines) {
        Map<String, Integer> counts = new HashMap<>();
        for (String line : lines) {
            if (line.length() <= 30) {
                counts.merge(line, 1, Integer::sum);
            }
        }
        List<String> result = new ArrayList<>(lines.size());
        for (String line : lines) {
            boolean repeated = counts.getOrDefault(line, 0) >= 3;
            boolean meaningful = line.contains("：") || line.contains(":")
                    || line.contains("【") || line.contains("】");
            if (!repeated || meaningful) {
                result.add(line);
            }
        }
        return result;
    }

    private List<String> dedupeAdjacent(List<String> lines) {
        List<String> result = new ArrayList<>(lines.size());
        for (String line : lines) {
            if (result.isEmpty() || !result.get(result.size() - 1).equals(line)) {
                result.add(line);
            }
        }
        return result;
    }
}
