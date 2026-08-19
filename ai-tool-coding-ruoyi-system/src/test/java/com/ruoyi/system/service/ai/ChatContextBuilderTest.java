package com.ruoyi.system.service.ai;

import java.util.ArrayList;
import java.util.List;
import com.ruoyi.system.domain.ai.ChatMessage;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatContextBuilderTest {
    private final ChatContextBuilder builder = new ChatContextBuilder();

    @Test
    void emptyHistoryAndOverview_returnsOnlySystemPrompt() {
        List<ChatMessage> result = builder.build(List.of(), null);
        assertEquals(1, result.size());
        assertEquals("system", result.get(0).getRole());
        assertTrue(result.get(0).getContent().contains("智能助手"));
    }

    @Test
    void withOverview_includesOverviewAsSystemMessage() {
        List<ChatMessage> result = builder.build(List.of(), "当前系统共有 2 条通知公告");
        assertEquals(2, result.size());
        assertEquals("system", result.get(0).getRole());
        assertEquals("system", result.get(1).getRole());
        assertTrue(result.get(1).getContent().contains("数据概述"));
        assertTrue(result.get(1).getContent().contains("2 条通知公告"));
    }

    @Test
    void withHistory_appendsAfterSystemMessages() {
        List<ChatMessage> history = List.of(
                new ChatMessage("user", "你好"),
                new ChatMessage("assistant", "你好,有什么可以帮你?"));
        List<ChatMessage> result = builder.build(history, null);
        // 系统提示 + 2 条历史
        assertEquals(3, result.size());
        assertEquals("user", result.get(1).getRole());
        assertEquals("assistant", result.get(2).getRole());
    }

    @Test
    void historyOverTwenty_truncatedToTwenty() {
        List<ChatMessage> history = new ArrayList<>();
        for (int i = 0; i < 25; i++) {
            history.add(new ChatMessage("user", "msg" + i));
        }
        List<ChatMessage> result = builder.build(history, null);
        // 系统提示 + 最近 20 条
        assertEquals(21, result.size());
        // 保留最后 20 条(末条为 msg24)
        assertEquals("msg24", result.get(20).getContent());
    }

    @Test
    void emptyOverviewString_treatedAsNoOverview() {
        List<ChatMessage> result = builder.build(List.of(), "");
        assertEquals(1, result.size());
    }
}
