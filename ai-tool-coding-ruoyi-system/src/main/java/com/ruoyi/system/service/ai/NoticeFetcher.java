package com.ruoyi.system.service.ai;

import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import com.ruoyi.system.domain.SysNotice;
import com.ruoyi.system.mapper.SysNoticeMapper;

/**
 * 查询 sys_notice 并生成概述文本(标题列表 + 每条正文前 80 字)。
 */
@Component
public class NoticeFetcher {

    private static final int MAX_NOTICES = 20;
    private static final int CONTENT_LIMIT = 80;

    @Autowired
    private SysNoticeMapper noticeMapper;

    public String fetchOverview() {
        SysNotice query = new SysNotice();
        query.setStatus("0");
        List<SysNotice> list = noticeMapper.selectNoticeList(query);
        if (list == null || list.isEmpty()) {
            return "当前系统暂无通知公告。";
        }
        int total = list.size();
        StringBuilder sb = new StringBuilder();
        sb.append("当前系统共有 ").append(total).append(" 条通知公告,最近 ")
          .append(Math.min(MAX_NOTICES, total)).append(" 条概述如下:\n");
        int count = 0;
        for (SysNotice n : list) {
            if (count >= MAX_NOTICES) {
                break;
            }
            String typeLabel = "2".equals(n.getNoticeType()) ? "[公告]" : "[通知]";
            String content = stripHtml(n.getNoticeContent() == null ? "" : n.getNoticeContent());
            if (content.length() > CONTENT_LIMIT) {
                content = content.substring(0, CONTENT_LIMIT);
            }
            sb.append(count + 1).append(". ").append(typeLabel).append(" ")
              .append(n.getNoticeTitle()).append(" - ").append(content).append("\n");
            count++;
        }
        return sb.toString();
    }

    private String stripHtml(String text) {
        return text.replaceAll("<[^>]+>", "");
    }
}
