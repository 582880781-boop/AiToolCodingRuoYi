package com.ruoyi.system.service.ai;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import com.alibaba.fastjson.JSON;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.system.domain.ai.ChatMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.ListOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RedisChatSessionStoreTest {
    @Mock private StringRedisTemplate redis;
    @Mock private HashOperations<String, Object, Object> hashOps;
    @Mock private ListOperations<String, String> listOps;
    @Mock private ZSetOperations<String, String> zsetOps;
    @InjectMocks private RedisChatSessionStore store;

    @BeforeEach
    void setup() {
        lenient().when(redis.opsForHash()).thenReturn(hashOps);
        lenient().when(redis.opsForList()).thenReturn(listOps);
        lenient().when(redis.opsForZSet()).thenReturn(zsetOps);
    }

    @Test
    void createSession_returnsIdAndStoresMeta() {
        String sessionId = store.createSession(1L, "测试会话");
        assertNotNull(sessionId);
        // meta 写入 5 个字段
        verify(hashOps, atLeast(5)).put(eq("ai:chat:session:" + sessionId + ":meta"), any(), any());
        // 加入用户的会话集合
        verify(zsetOps).add(eq("ai:chat:sessions:1"), eq(sessionId), anyDouble());
    }

    @Test
    void appendMessage_pushesJsonToList() {
        Map<Object, Object> meta = new HashMap<>();
        meta.put("userId", "1");
        meta.put("sessionId", "sess1");
        meta.put("title", "t");
        meta.put("createTime", "1");
        meta.put("updateTime", "2");
        when(hashOps.entries("ai:chat:session:sess1:meta")).thenReturn(meta);
        ChatMessage msg = new ChatMessage("user", "你好");
        msg.setMessageId("m1");
        store.appendMessage(1L, "sess1", msg);
        verify(listOps).rightPush(eq("ai:chat:session:sess1:msgs"), argThat(s -> s.contains("你好")));
    }

    @Test
    void getDetail_wrongUser_throws() {
        Map<Object, Object> meta = new HashMap<>();
        meta.put("userId", "999"); // 属于用户 999
        meta.put("sessionId", "sess1");
        meta.put("title", "t");
        meta.put("createTime", "1");
        meta.put("updateTime", "2");
        when(hashOps.entries("ai:chat:session:sess1:meta")).thenReturn(meta);
        assertThrows(ServiceException.class, () -> store.getDetail(1L, "sess1"));
    }

    @Test
    void getDetail_correctUser_returnsDetail() {
        Map<Object, Object> meta = new HashMap<>();
        meta.put("userId", "1");
        meta.put("sessionId", "sess1");
        meta.put("title", "我的会话");
        meta.put("createTime", "100");
        meta.put("updateTime", "200");
        when(hashOps.entries("ai:chat:session:sess1:meta")).thenReturn(meta);
        ChatMessage m = new ChatMessage("user", "hi");
        when(listOps.range("ai:chat:session:sess1:msgs", 0, -1))
                .thenReturn(List.of(JSON.toJSONString(m)));

        var detail = store.getDetail(1L, "sess1");

        assertEquals("sess1", detail.getSession().getSessionId());
        assertEquals("我的会话", detail.getSession().getTitle());
        assertEquals(1, detail.getMessages().size());
        assertEquals("hi", detail.getMessages().get(0).getContent());
    }

    @Test
    void deleteSession_removesKeys() {
        Map<Object, Object> meta = new HashMap<>();
        meta.put("userId", "1");
        meta.put("sessionId", "sess1");
        meta.put("title", "t");
        meta.put("createTime", "1");
        meta.put("updateTime", "2");
        when(hashOps.entries("ai:chat:session:sess1:meta")).thenReturn(meta);
        store.deleteSession(1L, "sess1");
        verify(redis).delete("ai:chat:session:sess1:meta");
        verify(redis).delete("ai:chat:session:sess1:msgs");
        verify(zsetOps).remove("ai:chat:sessions:1", "sess1");
    }

    @Test
    void getRecentMessages_returnsLastN() {
        ChatMessage m1 = new ChatMessage("user", "a");
        ChatMessage m2 = new ChatMessage("assistant", "b");
        when(listOps.range("ai:chat:session:sess1:msgs", 0, -1))
                .thenReturn(List.of(JSON.toJSONString(m1), JSON.toJSONString(m2)));
        Map<Object, Object> meta = new HashMap<>();
        meta.put("userId", "1");
        meta.put("sessionId", "sess1");
        meta.put("title", "t");
        meta.put("createTime", "1");
        meta.put("updateTime", "2");
        when(hashOps.entries("ai:chat:session:sess1:meta")).thenReturn(meta);

        List<ChatMessage> result = store.getRecentMessages(1L, "sess1", 10);
        assertEquals(2, result.size());
        assertEquals("a", result.get(0).getContent());
    }
}
