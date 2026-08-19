package com.ruoyi.system.service.ai;

import java.util.List;
import com.ruoyi.system.domain.ai.ChatMessage;
import com.ruoyi.system.domain.ai.ChatSession;
import com.ruoyi.system.domain.ai.ChatSessionDetail;

public interface ChatSessionStore {
    String createSession(Long userId, String title);
    List<ChatSession> listSessions(Long userId);
    ChatSessionDetail getDetail(Long userId, String sessionId);
    void deleteSession(Long userId, String sessionId);
    void appendMessage(Long userId, String sessionId, ChatMessage message);
    List<ChatMessage> getRecentMessages(Long userId, String sessionId, int limit);
}
