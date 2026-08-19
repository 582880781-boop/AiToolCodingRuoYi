package com.ruoyi.system.service.ai;

import java.util.List;
import com.ruoyi.system.domain.ai.ChatMessage;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class MockChatClientTest {
    @Test
    void returnsConfiguredReply() {
        MockChatClient client = new MockChatClient("我是 mock 回复");
        assertEquals("我是 mock 回复", client.call(List.of(new ChatMessage("user", "hi"))));
    }
}
