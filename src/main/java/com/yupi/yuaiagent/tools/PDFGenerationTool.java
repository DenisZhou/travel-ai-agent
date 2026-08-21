package com.yupi.yuaiagent.tools;

import cn.hutool.core.io.FileUtil;
import com.itextpdf.kernel.font.PdfFont;
import com.itextpdf.kernel.font.PdfFontFactory;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.io.font.PdfEncodings;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.element.Paragraph;
import com.yupi.yuaiagent.constant.FileConstant;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * PDF 生成工具
 */
public class PDFGenerationTool {

    @Tool(description = "Generate a Chinese travel plan PDF. Use a descriptive file name such as 杭州三日旅行计划.pdf", returnDirect = false)
    public String generatePDF(
            @ToolParam(description = "Travel PDF file name; .pdf will be appended automatically when omitted") String fileName,
            @ToolParam(description = "Complete travel plan content, including overview, daily itinerary, budget and notices") String content) {
        String fileDir = FileConstant.FILE_SAVE_DIR + "/pdf";
        String safeFileName = normalizePdfFileName(fileName);
        String filePath = fileDir + "/" + safeFileName;
        try {
            // 创建目录
            FileUtil.mkdir(fileDir);
            // 创建 PdfWriter 和 PdfDocument 对象
            try (PdfWriter writer = new PdfWriter(filePath);
                 PdfDocument pdf = new PdfDocument(writer);
                 Document document = new Document(pdf)) {
                PdfFont font = createChineseFont();
                document.setFont(font);
                // 创建段落
                Paragraph paragraph = new Paragraph(content);
                // 添加段落并关闭文档
                document.add(paragraph);
            }
            return "PDF generated successfully to: " + filePath;
        } catch (Exception e) {
            return "Error generating PDF: " + e.getMessage();
        }
    }

    private PdfFont createChineseFont() throws IOException {
        Path[] candidates = {
                Paths.get("src/main/resources/static/fonts/SourceHanSansSC-Regular.otf"),
                Paths.get("C:/Windows/Fonts/simhei.ttf"),
                Paths.get("C:/Windows/Fonts/msyh.ttc")
        };
        for (Path candidate : candidates) {
            if (Files.exists(candidate)) {
                return PdfFontFactory.createFont(
                        candidate.toAbsolutePath().toString(),
                        PdfEncodings.IDENTITY_H,
                        PdfFontFactory.EmbeddingStrategy.PREFER_EMBEDDED
                );
            }
        }
        throw new IOException("No supported Chinese font found. Add SourceHanSansSC-Regular.otf to src/main/resources/static/fonts");
    }

    private String normalizePdfFileName(String fileName) {
        String normalized = fileName == null ? "旅迹AI旅行计划" : fileName.trim();
        normalized = normalized.replaceAll("[\\\\/:*?\"<>|]", "-");
        if (normalized.isBlank()) {
            normalized = "旅迹AI旅行计划";
        }
        if (!normalized.toLowerCase().endsWith(".pdf")) {
            normalized += ".pdf";
        }
        return normalized;
    }
}
