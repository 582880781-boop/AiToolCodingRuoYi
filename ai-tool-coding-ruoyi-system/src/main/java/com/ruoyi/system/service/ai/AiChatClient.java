package com.ruoyi.system.service.ai;

import java.util.List;
import com.ruoyi.system.domain.ai.ChatMessage;

/**
 * AI 客户端抽象。无状态:每次调用传入完整消息列表(含历史)。
 * 实现可切换:MockChatClient(测试)、HttpAiChatClient(智谱 GLM)。
 */
public interface AiChatClient {
    String call(List<ChatMessage> messages);
}
