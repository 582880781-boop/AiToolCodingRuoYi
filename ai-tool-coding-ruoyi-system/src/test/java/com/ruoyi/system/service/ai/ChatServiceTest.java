package com.ruoyi.system.service.ai;

import java.util.List;
import com.ruoyi.system.domain.ai.ChatMessage;
import com.ruoyi.system.domain.ai.ChatSession;
import com.ruoyi.system.domain.ai.ChatSessionDetail;
import com.ruoyi.system.domain.ai.Intent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ChatServiceTest {
    @Mock private ChatSessionStore sessionStore;
    @Mock private IntentRouter intentRouter;
    @Mock private NoticeFetcher noticeFetcher;
    @Mock private ChatContextBuilder contextBuilder;
    @Mock private AiChatClient aiChatClient;
    @InjectMocks private ChatService chatService;

    @Test
    void sendMessage_normalChat_appendsUserAndAssistantMessages() {
        when(intentRouter.route("你好")).thenReturn(Intent.NORMAL_CHAT);
        when(sessionStore.getRecentMessages(eq(1L), eq("s1"), anyInt()))
                .thenReturn(List.of(new ChatMessage("user", "你好")));
        when(contextBuilder.build(anyList(), isNull()))
                .thenReturn(List.of(new ChatMessage("system", "sys"), new ChatMessage("user", "你好")));
        when(aiChatClient.call(anyList())).thenReturn("你好,我是助手");

        String reply = chatService.sendMessage("s1", "你好", 1L);

        assertEquals("你好,我是助手", reply);
        // 用户消息 + AI 消息各 append 一次
        verify(sessionStore, times(2)).appendMessage(eq(1L), eq("s1"), any(ChatMessage.class));
        // 普通对话不查公告
        verify(noticeFetcher, never()).fetchOverview();
    }

    @Test
    void sendMessage_queryNotice_fetchesOverviewAndPassesToContext() {
        when(intentRouter.route("有哪些公告")).thenReturn(Intent.QUERY_NOTICE);
        when(noticeFetcher.fetchOverview()).thenReturn("共有 2 条公告");
        when(sessionStore.getRecentMessages(eq(1L), eq("s1"), anyInt()))
                .thenReturn(List.of());
        when(contextBuilder.build(anyList(), eq("共有 2 条公告")))
                .thenReturn(List.of(new ChatMessage("system", "prompt")));
        when(aiChatClient.call(anyList())).thenReturn("系统有2条公告");

        String reply = chatService.sendMessage("s1", "有哪些公告", 1L);

        assertEquals("系统有2条公告", reply);
        verify(noticeFetcher).fetchOverview();
        verify(contextBuilder).build(anyList(), eq("共有 2 条公告"));
    }

    @Test
    void sendMessage_aiFails_returnsFallbackAndStoresIt() {
        when(intentRouter.route("hi")).thenReturn(Intent.NORMAL_CHAT);
        when(sessionStore.getRecentMessages(eq(1L), eq("s1"), anyInt())).thenReturn(List.of());
        when(contextBuilder.build(anyList(), isNull())).thenReturn(List.of(new ChatMessage("system", "s")));
        when(aiChatClient.call(anyList())).thenThrow(new RuntimeException("网络错误"));

        String reply = chatService.sendMessage("s1", "hi", 1L);

        assertTrue(reply.contains("不可用") || reply.contains("稍后"));
        // 兜底消息也被 append
        verify(sessionStore, times(2)).appendMessage(eq(1L), eq("s1"), any(ChatMessage.class));
    }

    @Test
    void sendMessage_noticeFails_continuesWithoutOverview() {
        when(intentRouter.route("公告")).thenReturn(Intent.QUERY_NOTICE);
        when(noticeFetcher.fetchOverview()).thenThrow(new RuntimeException("DB错误"));
        when(sessionStore.getRecentMessages(eq(1L), eq("s1"), anyInt())).thenReturn(List.of());
        when(contextBuilder.build(anyList(), isNull())).thenReturn(List.of(new ChatMessage("system", "s")));
        when(aiChatClient.call(anyList())).thenReturn("回复");

        String reply = chatService.sendMessage("s1", "公告", 1L);

        assertEquals("回复", reply);
        // 概述失败不阻断,overview 为 null
        verify(contextBuilder).build(anyList(), isNull());
    }

    @Test
    void createSession_delegatesToStore() {
        when(sessionStore.createSession(1L, "新话题")).thenReturn("sid123");
        assertEquals("sid123", chatService.createSession("新话题", 1L));
    }

    @Test
    void getDetail_delegatesToStore() {
        ChatSessionDetail detail = new ChatSessionDetail();
        when(sessionStore.getDetail(1L, "s1")).thenReturn(detail);
        assertSame(detail, chatService.getDetail("s1", 1L));
    }

    @Test
    void deleteSession_delegatesToStore() {
        chatService.deleteSession("s1", 1L);
        verify(sessionStore).deleteSession(1L, "s1");
    }

    @Test
    void listSessions_delegatesToStore() {
        when(sessionStore.listSessions(1L)).thenReturn(List.of());
        assertEquals(0, chatService.listSessions(1L).size());
    }
}
