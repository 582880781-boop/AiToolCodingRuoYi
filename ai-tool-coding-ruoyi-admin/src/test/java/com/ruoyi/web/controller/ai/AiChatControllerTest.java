package com.ruoyi.web.controller.ai;

import java.util.Map;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.utils.ShiroUtils;
import com.ruoyi.system.service.ai.ChatService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.MockedStatic;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AiChatControllerTest {
    @Mock private ChatService chatService;
    @InjectMocks private AiChatController controller;

    @Test
    void sendMessage_returnsReplyInData() {
        when(chatService.sendMessage("s1", "你好", 1L)).thenReturn("回复");
        try (MockedStatic<ShiroUtils> ms = mockStatic(ShiroUtils.class)) {
            ms.when(ShiroUtils::getUserId).thenReturn(1L);
            AjaxResult result = controller.sendMessage("s1", Map.of("text", "你好"));
            assertEquals(AjaxResult.Type.SUCCESS.value(), result.get("code"));
            assertEquals("回复", result.get("data"));
        }
    }

    @Test
    void createSession_returnsSessionId() {
        when(chatService.createSession("t", 1L)).thenReturn("sid");
        try (MockedStatic<ShiroUtils> ms = mockStatic(ShiroUtils.class)) {
            ms.when(ShiroUtils::getUserId).thenReturn(1L);
            AjaxResult result = controller.createSession(Map.of("title", "t"));
            assertEquals("sid", result.get("data"));
        }
    }

    @Test
    void deleteSession_returnsSuccess() {
        try (MockedStatic<ShiroUtils> ms = mockStatic(ShiroUtils.class)) {
            ms.when(ShiroUtils::getUserId).thenReturn(1L);
            AjaxResult result = controller.deleteSession("s1");
            verify(chatService).deleteSession("s1", 1L);
            assertEquals(AjaxResult.Type.SUCCESS.value(), result.get("code"));
        }
    }
}
