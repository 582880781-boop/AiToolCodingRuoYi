package com.ruoyi.system.service.ai;

import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.ruoyi.system.domain.ai.ChatMessage;
import com.ruoyi.system.domain.ai.ChatSession;
import com.ruoyi.system.domain.ai.ChatSessionDetail;
import com.ruoyi.system.domain.ai.Intent;

@Service
public class ChatService {

    private static final int HISTORY_LIMIT = 20;
    private static final String FALLBACK_MSG = "AI 服务暂时不可用,请稍后重试。";

    @Autowired private ChatSessionStore sessionStore;
    @Autowired private IntentRouter intentRouter;
    @Autowired private NoticeFetcher noticeFetcher;
    @Autowired private ChatContextBuilder contextBuilder;
    @Autowired private AiChatClient aiChatClient;

    public String sendMessage(String sessionId, String text, Long userId) {
        Intent intent = intentRouter.route(text);
        ChatMessage userMsg = new ChatMessage("user", text);
        userMsg.setIntent(intent.name());
        sessionStore.appendMessage(userId, sessionId, userMsg);

        String overview = null;
        if (intent == Intent.QUERY_NOTICE) {
            try {
                overview = noticeFetcher.fetchOverview();
            } catch (Exception e) {
                overview = null;
            }
        }

        List<ChatMessage> history = sessionStore.getRecentMessages(userId, sessionId, HISTORY_LIMIT);
        List<ChatMessage> prompt = contextBuilder.build(history, overview);

        String reply;
        try {
            reply = aiChatClient.call(prompt);
        } catch (Exception e) {
            reply = FALLBACK_MSG;
        }
        sessionStore.appendMessage(userId, sessionId, new ChatMessage("assistant", reply));
        return reply;
    }

    public String createSession(String title, Long userId) {
        return sessionStore.createSession(userId, title);
    }

    public List<ChatSession> listSessions(Long userId) {
        return sessionStore.listSessions(userId);
    }

    public ChatSessionDetail getDetail(String sessionId, Long userId) {
        return sessionStore.getDetail(userId, sessionId);
    }

    public void deleteSession(String sessionId, Long userId) {
        sessionStore.deleteSession(userId, sessionId);
    }
}
