package com.allergyllm.platform.rag.document;

import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;

@Component
public class DocxDocumentParser implements DocumentParser {

    @Override
    public boolean supports(String extension) {
        return "docx".equals(extension);
    }

    @Override
    public String parse(byte[] bytes, String fileName) {
        try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(bytes))) {
            StringBuilder builder = new StringBuilder();
            for (XWPFParagraph paragraph : document.getParagraphs()) {
                append(builder, paragraph.getText());
            }
            for (XWPFTable table : document.getTables()) {
                for (XWPFTableRow row : table.getRows()) {
                    StringBuilder line = new StringBuilder();
                    for (XWPFTableCell cell : row.getTableCells()) {
                        if (!line.isEmpty()) {
                            line.append('\t');
                        }
                        line.append(cell.getText());
                    }
                    append(builder, line.toString());
                }
            }
            return builder.toString();
        } catch (Exception ex) {
            throw new IllegalArgumentException("DOCX 解析失败：" + ex.getMessage(), ex);
        }
    }

    private void append(StringBuilder builder, String value) {
        if (value != null && !value.isBlank()) {
            builder.append(value.trim()).append('\n');
        }
    }
}
