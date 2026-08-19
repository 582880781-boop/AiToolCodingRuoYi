package com.ruoyi.system.domain.ai;

import java.io.Serializable;
import java.util.List;

public class ChatSessionDetail implements Serializable {
    private static final long serialVersionUID = 1L;

    private ChatSession session;
    private List<ChatMessage> messages;

    public ChatSession getSession() { return session; }
    public void setSession(ChatSession session) { this.session = session; }
    public List<ChatMessage> getMessages() { return messages; }
    public void setMessages(List<ChatMessage> messages) { this.messages = messages; }
}
