package com.yupi.yuaiagent.rag;

import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class TravelAppDocumentLoaderTest {

    @Resource
    private TravelAppDocumentLoader travelAppDocumentLoader;

    @Test
    void loadMarkdowns() {
        var documents = travelAppDocumentLoader.loadMarkdowns();
        assertFalse(documents.isEmpty());
        assertTrue(documents.stream().allMatch(document -> document.getMetadata().containsKey("category")));
        assertTrue(documents.stream().anyMatch(document -> "行前准备".equals(document.getMetadata().get("category"))));
        assertTrue(documents.stream().anyMatch(document -> "行程规划".equals(document.getMetadata().get("category"))));
        assertTrue(documents.stream().anyMatch(document -> "安全避坑".equals(document.getMetadata().get("category"))));
    }
}
