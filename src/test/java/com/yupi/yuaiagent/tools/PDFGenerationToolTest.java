package com.yupi.yuaiagent.tools;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Files;
import java.nio.file.Paths;
import com.yupi.yuaiagent.constant.FileConstant;

class PDFGenerationToolTest {

    @Test
    void generatePDF() {
        PDFGenerationTool tool = new PDFGenerationTool();
        String fileName = "杭州三日旅行计划";
        String content = "杭州三日旅行计划\n第一天：西湖\n第二天：灵隐寺与龙井村\n第三天：西溪湿地\n预算：4000元";
        String result = tool.generatePDF(fileName, content);
        assertNotNull(result);
        assertTrue(result.endsWith("杭州三日旅行计划.pdf"));
        assertFalse(result.startsWith("Error generating PDF"));
        assertTrue(Files.exists(Paths.get(FileConstant.FILE_SAVE_DIR, "pdf", "杭州三日旅行计划.pdf")));
    }
}
