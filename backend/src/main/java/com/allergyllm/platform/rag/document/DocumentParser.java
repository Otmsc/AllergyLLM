package com.allergyllm.platform.rag.document;

public interface DocumentParser {

    boolean supports(String extension);

    String parse(byte[] bytes, String fileName);

    /** 带解析元信息的结果：ocrApplied=true 表示文本来自 OCR，置信度低，需人工逐字核对。 */
    record ParseOutcome(String text, boolean ocrApplied) {
    }

    default ParseOutcome parseDetailed(byte[] bytes, String fileName) {
        return new ParseOutcome(parse(bytes, fileName), false);
    }
}
