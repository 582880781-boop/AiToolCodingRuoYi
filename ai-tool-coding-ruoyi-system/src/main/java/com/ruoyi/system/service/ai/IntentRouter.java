package com.ruoyi.system.service.ai;

import java.util.List;
import org.springframework.stereotype.Component;
import com.ruoyi.system.domain.ai.Intent;

/**
 * 关键词路由:判断用户输入是否需要查询通知公告。
 */
@Component
public class IntentRouter {

    private static final List<String> NOTICE_KEYWORDS = List.of(
            "公告", "通知", "通告", "notice", "announcement");

    public Intent route(String text) {
        if (text == null || text.isBlank()) {
            return Intent.NORMAL_CHAT;
        }
        String lower = text.toLowerCase();
        for (String kw : NOTICE_KEYWORDS) {
            if (lower.contains(kw)) {
                return Intent.QUERY_NOTICE;
            }
        }
        return Intent.NORMAL_CHAT;
    }
}
