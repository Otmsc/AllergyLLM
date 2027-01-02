package com.allergyllm.platform.rag.document;

import com.allergyllm.platform.rag.RagProperties;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class PdfDocumentParser implements DocumentParser {

    private static final Logger log = LoggerFactory.getLogger(PdfDocumentParser.class);
    /** 命令模板分词：支持双引号包裹含空格的参数。 */
    private static final Pattern COMMAND_TOKEN = Pattern.compile("\"([^\"]*)\"|(\\S+)");

    private final RagProperties properties;

    public PdfDocumentParser(RagProperties properties) {
        this.properties = properties;
    }

    @Override
    public boolean supports(String extension) {
        return "pdf".equals(extension);
    }

    @Override
    public String parse(byte[] bytes, String fileName) {
        return parseDetailed(bytes, fileName).text();
    }

    @Override
    public ParseOutcome parseDetailed(byte[] bytes, String fileName) {
        String text;
        int pages;
        try (PDDocument document = Loader.loadPDF(bytes)) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            text = stripper.getText(document);
            pages = Math.max(document.getNumberOfPages(), 1);
        } catch (Exception ex) {
            throw new IllegalArgumentException(
                    "PDF 解析失败，可能为加密或损坏的 PDF：" + ex.getMessage(), ex);
        }
        RagProperties.Ocr ocr = properties.getOcr();
        int charsPerPage = text.strip().length() / pages;
        if (charsPerPage >= ocr.getMinCharsPerPage()) {
            return new ParseOutcome(text, false);
        }
        if (!ocr.isEnabled() || ocr.getCommand() == null || ocr.getCommand().isBlank()) {
            throw new IllegalArgumentException(
                    "PDF 内嵌文本过少（平均每页 " + charsPerPage + " 字），判定为扫描版；"
                            + "当前未启用 OCR（可通过 app.rag.ocr.* 配置外部 OCR 命令），"
                            + "请改用带文本层的 PDF 或粘贴文本上传");
        }
        String ocrText = runExternalOcr(bytes, ocr);
        if (ocrText.strip().length() < 30) {
            throw new IllegalArgumentException("OCR 输出有效文本不足 30 字，无法入库，请检查扫描件质量或 OCR 配置");
        }
        log.warn("PDF 走外部 OCR 提取 file={} pages={} chars={}（低置信度，需人工逐字核对）",
                fileName, pages, ocrText.strip().length());
        return new ParseOutcome(ocrText, true);
    }

    /** 外部 OCR：临时 PDF 交给配置的命令处理，stdout（重定向到临时文件）即 UTF-8 文本。 */
    private String runExternalOcr(byte[] bytes, RagProperties.Ocr ocr) {
        Path input = null;
        Path output = null;
        try {
            input = Files.createTempFile("rag-ocr-", ".pdf");
            output = Files.createTempFile("rag-ocr-", ".txt");
            Files.write(input, bytes);
            List<String> command = tokenizeCommand(ocr.getCommand(), input.toString());
            ProcessBuilder builder = new ProcessBuilder(command);
            builder.redirectOutput(output.toFile());
            builder.redirectError(ProcessBuilder.Redirect.DISCARD);
            Process process = builder.start();
            boolean finished = process.waitFor(ocr.getTimeoutMs(), TimeUnit.MILLISECONDS);
            if (!finished) {
                process.destroyForcibly();
                throw new IllegalArgumentException(
                        "OCR 处理超时（>" + ocr.getTimeoutMs() + "ms），已终止外部进程");
            }
            if (process.exitValue() != 0) {
                throw new IllegalArgumentException("OCR 命令退出码 " + process.exitValue() + "，提取失败");
            }
            return Files.readString(output, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalArgumentException("OCR 处理被中断", ex);
        } catch (Exception ex) {
            throw new IllegalArgumentException("OCR 命令执行失败：" + ex.getMessage(), ex);
        } finally {
            deleteQuietly(input);
            deleteQuietly(output);
        }
    }

    private List<String> tokenizeCommand(String template, String filePath) {
        List<String> tokens = new ArrayList<>();
        Matcher matcher = COMMAND_TOKEN.matcher(template);
        while (matcher.find()) {
            String token = matcher.group(1) != null ? matcher.group(1) : matcher.group(2);
            tokens.add(token.replace("{file}", filePath));
        }
        if (tokens.isEmpty()) {
            throw new IllegalArgumentException("OCR 命令模板为空");
        }
        return tokens;
    }

    private void deleteQuietly(Path path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (Exception ex) {
            log.warn("清理 OCR 临时文件失败 path={}：{}", path, ex.getMessage());
        }
    }
}
