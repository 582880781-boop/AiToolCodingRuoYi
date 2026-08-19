package com.ruoyi.system.service.ai;

import com.ruoyi.system.domain.ai.Intent;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class IntentRouterTest {
    private final IntentRouter router = new IntentRouter();

    @Test
    void noticeKeyword_triggersQueryNotice() {
        assertEquals(Intent.QUERY_NOTICE, router.route("有哪些通知公告?"));
        assertEquals(Intent.QUERY_NOTICE, router.route("帮我看看最近的公告"));
        assertEquals(Intent.QUERY_NOTICE, router.route("系统里有没有通知?"));
        assertEquals(Intent.QUERY_NOTICE, router.route("notice 列表"));
        assertEquals(Intent.QUERY_NOTICE, router.route("通告"));
    }

    @Test
    void nonNoticeText_isNormalChat() {
        assertEquals(Intent.NORMAL_CHAT, router.route("今天天气怎么样?"));
        assertEquals(Intent.NORMAL_CHAT, router.route("帮我写段 Java 代码"));
    }

    @Test
    void blankText_isNormalChat() {
        assertEquals(Intent.NORMAL_CHAT, router.route(""));
        assertEquals(Intent.NORMAL_CHAT, router.route("   "));
    }

    @Test
    void caseInsensitive() {
        assertEquals(Intent.QUERY_NOTICE, router.route("NOTICE please"));
        assertEquals(Intent.QUERY_NOTICE, router.route("ANNOUNCEMENT"));
    }
}
