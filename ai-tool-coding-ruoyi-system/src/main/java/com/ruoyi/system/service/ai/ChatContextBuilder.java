package com.ruoyi.system.service.ai;

import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;
import com.ruoyi.system.domain.ai.ChatMessage;

/**
 * 组装发给 AI 的消息列表(无状态调用:每次显式携带历史)。
 * 顺序:系统提示 + (数据概述,若有) + 最近 N 轮历史。
 */
@Component
public class ChatContextBuilder {

    private static final String SYSTEM_PROMPT =
            "你是 RuoYi 系统的智能助手。当用户提供\"数据概述\"时," +
            "请基于概述内容回答关于通知公告的问题,不要编造概述中不存在的内容。";

    private static final int MAX_HISTORY = 20;

    public List<ChatMessage> build(List<ChatMessage> history, String dataOverview) {
        List<ChatMessage> result = new ArrayList<>();
        result.add(new ChatMessage("system", SYSTEM_PROMPT));
        if (dataOverview != null && !dataOverview.isEmpty()) {
            result.add(new ChatMessage("system", "数据概述:\n" + dataOverview));
        }
        if (history != null && !history.isEmpty()) {
            int from = Math.max(0, history.size() - MAX_HISTORY);
            result.addAll(history.subList(from, history.size()));
        }
        return result;
    }
}
