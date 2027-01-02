package com.allergyllm.platform.rag.document;

import com.allergyllm.platform.rag.RagProperties;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PdfDocumentParserTest {

    private static final boolean WINDOWS =
            System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("win");
    private static final String OCR_TEXT =
            "阿莫西林胶囊说明书 OCR 测试输出：对青霉素类过敏者禁用本品，用药前请核对过敏史并咨询医师。";

    @TempDir
    Path tempDir;

    @Test
    void scannedPdfWithoutOcrConfiguredFailsWithClearMessage() throws Exception {
        PdfDocumentParser parser = new PdfDocumentParser(new RagProperties());

        assertThatThrownBy(() -> parser.parse(blankPdf(), "scan.pdf"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("扫描版")
                .hasMessageContaining("OCR");
    }

    @Test
    void scannedPdfUsesExternalOcrWhenEnabled() throws Exception {
        Path stub = tempDir.resolve("ocr-stub.txt");
        Files.writeString(stub, OCR_TEXT, StandardCharsets.UTF_8);
        RagProperties properties = new RagProperties();
        properties.getOcr().setEnabled(true);
        properties.getOcr().setCommand(WINDOWS
                ? "cmd /c type \"" + stub + "\""
                : "/bin/cat \"" + stub + "\"");
        PdfDocumentParser parser = new PdfDocumentParser(properties);

        DocumentParser.ParseOutcome outcome = parser.parseDetailed(blankPdf(), "scan.pdf");

        assertThat(outcome.ocrApplied()).isTrue();
        assertThat(outcome.text()).contains("对青霉素类过敏者禁用");
    }

    @Test
    void ocrOutputTooShortIsRejected() throws Exception {
        Path stub = tempDir.resolve("ocr-short.txt");
        Files.writeString(stub, "太短", StandardCharsets.UTF_8);
        RagProperties properties = new RagProperties();
        properties.getOcr().setEnabled(true);
        properties.getOcr().setCommand(WINDOWS
                ? "cmd /c type \"" + stub + "\""
                : "/bin/cat \"" + stub + "\"");
        PdfDocumentParser parser = new PdfDocumentParser(properties);

        assertThatThrownBy(() -> parser.parse(blankPdf(), "scan.pdf"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("不足 30");
    }

    @Test
    void ocrTimeoutKillsExternalProcess() throws Exception {
        RagProperties properties = new RagProperties();
        properties.getOcr().setEnabled(true);
        properties.getOcr().setTimeoutMs(300);
        properties.getOcr().setCommand(WINDOWS
                ? "cmd /c ping -n 5 127.0.0.1"
                : "/bin/sleep 5");
        PdfDocumentParser parser = new PdfDocumentParser(properties);

        assertThatThrownBy(() -> parser.parse(blankPdf(), "scan.pdf"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("超时");
    }

    @Test
    void textPdfDoesNotTriggerOcr() throws Exception {
        RagProperties properties = new RagProperties();
        properties.getOcr().setEnabled(true);
        properties.getOcr().setCommand("this-command-must-not-run");
        PdfDocumentParser parser = new PdfDocumentParser(properties);

        DocumentParser.ParseOutcome outcome = parser.parseDetailed(textPdf(), "label.pdf");

        assertThat(outcome.ocrApplied()).isFalse();
        assertThat(outcome.text()).contains("Amoxicillin capsules label text");
    }

    private byte[] blankPdf() throws Exception {
        try (PDDocument document = new PDDocument()) {
            document.addPage(new PDPage());
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            return out.toByteArray();
        }
    }

    private byte[] textPdf() throws Exception {
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                content.beginText();
                content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                content.newLineAtOffset(50, 700);
                content.showText("Amoxicillin capsules label text: contraindicated in patients "
                        + "with penicillin allergy. Consult a physician before use.");
                content.endText();
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            return out.toByteArray();
        }
    }
}
