package com.ruoyi.system.service.ai;

import java.util.Collections;
import java.util.List;
import com.ruoyi.system.domain.SysNotice;
import com.ruoyi.system.mapper.SysNoticeMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NoticeFetcherTest {
    @Mock
    private SysNoticeMapper noticeMapper;
    @InjectMocks
    private NoticeFetcher fetcher;

    @Test
    void emptyResult_returnsNoNotice() {
        when(noticeMapper.selectNoticeList(any(SysNotice.class))).thenReturn(Collections.emptyList());
        assertEquals("当前系统暂无通知公告。", fetcher.fetchOverview());
    }

    @Test
    void hasNotices_returnsOverviewWithTitles() {
        SysNotice n1 = new SysNotice();
        n1.setNoticeTitle("关于放假的通知");
        n1.setNoticeType("1");
        n1.setNoticeContent("各部门:下周一放假一天。");
        SysNotice n2 = new SysNotice();
        n2.setNoticeTitle("系统升级公告");
        n2.setNoticeType("2");
        n2.setNoticeContent("<p>系统将于</p><p>今晚升级</p>");
        when(noticeMapper.selectNoticeList(any(SysNotice.class))).thenReturn(List.of(n1, n2));

        String overview = fetcher.fetchOverview();

        assertTrue(overview.contains("当前系统共有 2 条通知公告"));
        assertTrue(overview.contains("[通知] 关于放假的通知"));
        assertTrue(overview.contains("[公告] 系统升级公告"));
        // HTML 标签被去除
        assertTrue(!overview.contains("<p>"));
    }

    @Test
    void longContent_truncatedTo80() {
        String longText = "A".repeat(200);
        SysNotice n = new SysNotice();
        n.setNoticeTitle("标题");
        n.setNoticeType("1");
        n.setNoticeContent(longText);
        when(noticeMapper.selectNoticeList(any(SysNotice.class))).thenReturn(List.of(n));

        String overview = fetcher.fetchOverview();

        // 每条概述正文截断到 80 字
        assertTrue(overview.contains("A".repeat(80)));
        assertTrue(!overview.contains("A".repeat(81)));
    }
}
