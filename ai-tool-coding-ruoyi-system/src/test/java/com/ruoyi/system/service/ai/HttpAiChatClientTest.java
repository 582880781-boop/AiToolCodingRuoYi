package com.ruoyi.system.service.ai;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class HttpAiChatClientTest {
    @Test
    void parseReply_extractsContentFromChoices() {
        HttpAiChatClient client = new HttpAiChatClient("https://open.bigmodel.cn/api/paas/v4/", "k", "glm-5.2");
        String json = "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"你好,我是GLM\"}}]}";
        assertEquals("你好,我是GLM", client.parseReply(json));
    }

    @Test
    void buildBody_containsModelAndMessages() {
        HttpAiChatClient client = new HttpAiChatClient("u", "k", "glm-5.2");
        String body = client.buildBody(java.util.List.of(
                new com.ruoyi.system.domain.ai.ChatMessage("user", "hi")));
        assertTrue(body.contains("\"model\":\"glm-5.2\""));
        assertTrue(body.contains("\"role\":\"user\""));
        assertTrue(body.contains("\"content\":\"hi\""));
    }

    private static void assertTrue(boolean v) { org.junit.jupiter.api.Assertions.assertTrue(v); }
}
