package com.ruoyi.system.service.ai;

import java.util.List;
import com.ruoyi.system.domain.ai.ChatMessage;

/** 测试用 mock 实现,返回构造时配置的固定文本。 */
public class MockChatClient implements AiChatClient {
    private final String reply;
    public MockChatClient(String reply) { this.reply = reply; }
    @Override
    public String call(List<ChatMessage> messages) { return reply; }
}
