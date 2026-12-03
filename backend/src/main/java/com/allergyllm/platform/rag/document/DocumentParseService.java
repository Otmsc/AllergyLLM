package com.hnucm.allergy.rag.document;

import com.hnucm.allergy.common.BizException;
import com.hnucm.allergy.common.ErrorCode;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;

@Service
public class DocumentParseService {

    private final List<DocumentParser> parsers;

    public DocumentParseService(List<DocumentParser> parsers) {
        this.parsers = parsers;
    }

    public String parse(String fileName, byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw new BizException(ErrorCode.VALIDATION, "文档内容为空");
        }
        String extension = extension(fileName);
        for (DocumentParser parser : parsers) {
            if (parser.supports(extension)) {
                try {
                    return parser.parse(bytes, fileName);
                } catch (IllegalArgumentException ex) {
                    throw new BizException(ErrorCode.VALIDATION, ex.getMessage());
                }
            }
        }
        if (looksLikeText(bytes)) {
            return TextDocumentParser.decode(bytes);
        }
        throw new BizException(ErrorCode.VALIDATION,
                "不支持的文件格式，当前支持 TXT/MD/CSV/DOCX/PDF");
    }

    public String extension(String fileName) {
        if (fileName == null) {
            return "";
        }
        int index = fileName.lastIndexOf('.');
        if (index < 0 || index == fileName.length() - 1) {
            return "";
        }
        return fileName.substring(index + 1).toLowerCase(Locale.ROOT);
    }

    private boolean looksLikeText(byte[] bytes) {
        int limit = Math.min(bytes.length, 2048);
        for (int i = 0; i < limit; i++) {
            if (bytes[i] == 0) {
                return false;
            }
        }
        return true;
    }
}
