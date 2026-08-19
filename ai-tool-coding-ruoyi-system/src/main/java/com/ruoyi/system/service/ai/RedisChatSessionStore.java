package com.ruoyi.system.service.ai;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import com.alibaba.fastjson.JSON;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.system.domain.ai.ChatMessage;
import com.ruoyi.system.domain.ai.ChatSession;
import com.ruoyi.system.domain.ai.ChatSessionDetail;

@Component
public class RedisChatSessionStore implements ChatSessionStore {

    private static final String KEY_META = "ai:chat:session:%s:meta";
    private static final String KEY_MSGS = "ai:chat:session:%s:msgs";
    private static final String KEY_SESSIONS = "ai:chat:sessions:%s";

    @Autowired
    private StringRedisTemplate redis;

    @Override
    public String createSession(Long userId, String title) {
        String sessionId = UUID.randomUUID().toString().replace("-", "");
        long now = System.currentTimeMillis();
        String metaKey = String.format(KEY_META, sessionId);
        redis.opsForHash().put(metaKey, "sessionId", sessionId);
        redis.opsForHash().put(metaKey, "userId", String.valueOf(userId));
        redis.opsForHash().put(metaKey, "title", title == null ? "新会话" : title);
        redis.opsForHash().put(metaKey, "createTime", String.valueOf(now));
        redis.opsForHash().put(metaKey, "updateTime", String.valueOf(now));
        redis.opsForZSet().add(String.format(KEY_SESSIONS, userId), sessionId, now);
        return sessionId;
    }

    @Override
    public List<ChatSession> listSessions(Long userId) {
        Set<String> ids = redis.opsForZSet().reverseRange(String.format(KEY_SESSIONS, userId), 0, -1);
        if (ids == null || ids.isEmpty()) {
            return Collections.emptyList();
        }
        List<ChatSession> list = new ArrayList<>();
        for (String sid : ids) {
            ChatSession s = loadMeta(sid);
            if (s != null) {
                list.add(s);
            }
        }
        return list;
    }

    @Override
    public ChatSessionDetail getDetail(Long userId, String sessionId) {
        ChatSession session = loadMeta(sessionId);
        if (session == null || !userId.equals(session.getUserId())) {
            throw new ServiceException("无权访问该会话");
        }
        List<String> raw = redis.opsForList().range(String.format(KEY_MSGS, sessionId), 0, -1);
        List<ChatMessage> messages = new ArrayList<>();
        if (raw != null) {
            for (String s : raw) {
                messages.add(JSON.parseObject(s, ChatMessage.class));
            }
        }
        ChatSessionDetail detail = new ChatSessionDetail();
        detail.setSession(session);
        detail.setMessages(messages);
        return detail;
    }

    @Override
    public void deleteSession(Long userId, String sessionId) {
        ChatSession session = loadMeta(sessionId);
        if (session == null || !userId.equals(session.getUserId())) {
            throw new ServiceException("无权访问该会话");
        }
        redis.delete(String.format(KEY_META, sessionId));
        redis.delete(String.format(KEY_MSGS, sessionId));
        redis.opsForZSet().remove(String.format(KEY_SESSIONS, userId), sessionId);
    }

    @Override
    public void appendMessage(Long userId, String sessionId, ChatMessage message) {
        ChatSession session = loadMeta(sessionId);
        if (session == null || !userId.equals(session.getUserId())) {
            throw new ServiceException("无权访问该会话");
        }
        if (message.getMessageId() == null) {
            message.setMessageId(UUID.randomUUID().toString().replace("-", ""));
        }
        if (message.getCreateTime() == 0) {
            message.setCreateTime(System.currentTimeMillis());
        }
        redis.opsForList().rightPush(String.format(KEY_MSGS, sessionId), JSON.toJSONString(message));
        long now = System.currentTimeMillis();
        redis.opsForHash().put(String.format(KEY_META, sessionId), "updateTime", String.valueOf(now));
        redis.opsForZSet().add(String.format(KEY_SESSIONS, userId), sessionId, now);
    }

    @Override
    public List<ChatMessage> getRecentMessages(Long userId, String sessionId, int limit) {
        ChatSession session = loadMeta(sessionId);
        if (session == null || !userId.equals(session.getUserId())) {
            throw new ServiceException("无权访问该会话");
        }
        List<String> raw = redis.opsForList().range(String.format(KEY_MSGS, sessionId), 0, -1);
        if (raw == null || raw.isEmpty()) {
            return Collections.emptyList();
        }
        int from = Math.max(0, raw.size() - limit);
        List<ChatMessage> result = new ArrayList<>();
        for (String s : raw.subList(from, raw.size())) {
            result.add(JSON.parseObject(s, ChatMessage.class));
        }
        return result;
    }

    private ChatSession loadMeta(String sessionId) {
        Map<Object, Object> meta = redis.opsForHash().entries(String.format(KEY_META, sessionId));
        if (meta == null || meta.isEmpty()) {
            return null;
        }
        ChatSession s = new ChatSession();
        s.setSessionId((String) meta.get("sessionId"));
        s.setUserId(Long.valueOf((String) meta.get("userId")));
        s.setTitle((String) meta.get("title"));
        s.setCreateTime(Long.valueOf((String) meta.get("createTime")));
        s.setUpdateTime(Long.valueOf((String) meta.get("updateTime")));
        return s;
    }
}
