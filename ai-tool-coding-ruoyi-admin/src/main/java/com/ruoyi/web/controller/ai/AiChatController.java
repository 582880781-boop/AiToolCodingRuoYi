package com.ruoyi.web.controller.ai;

import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.utils.ShiroUtils;
import com.ruoyi.system.domain.ai.ChatSession;
import com.ruoyi.system.domain.ai.ChatSessionDetail;
import com.ruoyi.system.service.ai.ChatService;

@Controller
@RequestMapping("/ai/chat")
public class AiChatController extends BaseController
{
    private String prefix = "ai/chat";

    @Autowired
    private ChatService chatService;

    @GetMapping
    public String chat() {
        return prefix;
    }

    @PostMapping("/session")
    @ResponseBody
    public AjaxResult createSession(@RequestBody(required = false) Map<String, String> body) {
        String title = body == null ? null : body.get("title");
        String sessionId = chatService.createSession(title, ShiroUtils.getUserId());
        return AjaxResult.success(sessionId);
    }

    @GetMapping("/sessions")
    @ResponseBody
    public AjaxResult listSessions() {
        List<ChatSession> list = chatService.listSessions(ShiroUtils.getUserId());
        return AjaxResult.success(list);
    }

    @GetMapping("/session/{sessionId}")
    @ResponseBody
    public AjaxResult getDetail(@PathVariable String sessionId) {
        ChatSessionDetail detail = chatService.getDetail(sessionId, ShiroUtils.getUserId());
        return AjaxResult.success(detail);
    }

    @DeleteMapping("/session/{sessionId}")
    @ResponseBody
    public AjaxResult deleteSession(@PathVariable String sessionId) {
        chatService.deleteSession(sessionId, ShiroUtils.getUserId());
        return AjaxResult.success();
    }

    @PostMapping("/session/{sessionId}/message")
    @ResponseBody
    public AjaxResult sendMessage(@PathVariable String sessionId, @RequestBody Map<String, String> body) {
        String text = body.get("text");
        String reply = chatService.sendMessage(sessionId, text, ShiroUtils.getUserId());
        return AjaxResult.success(reply);
    }
}
