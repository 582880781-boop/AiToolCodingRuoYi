package com.ruoyi.system.service.ai;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.util.List;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.ruoyi.system.domain.ai.ChatMessage;

/**
 * 智谱 GLM 客户端,走 OpenAI 兼容端点(JDK HttpClient)。
 * 无状态:每次 call 传入完整消息列表(含历史)。
 */
public class HttpAiChatClient implements AiChatClient {

    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final HttpClient httpClient;

    public HttpAiChatClient(String baseUrl, String apiKey, String model) {
        this(baseUrl, apiKey, model, HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10)).build());
    }

    HttpAiChatClient(String baseUrl, String apiKey, String model, HttpClient httpClient) {
        this.baseUrl = baseUrl;
        this.apiKey = apiKey;
        this.model = model;
        this.httpClient = httpClient;
    }

    @Override
    public String call(List<ChatMessage> messages) {
        String body = buildBody(messages);
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "chat/completions"))
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .timeout(Duration.ofSeconds(30))
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        try {
            HttpResponse<String> resp = httpClient.send(req, BodyHandlers.ofString());
            if (resp.statusCode() != 200) {
                throw new RuntimeException("AI 调用失败,状态码: " + resp.statusCode());
            }
            return parseReply(resp.body());
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("AI 调用异常: " + e.getMessage(), e);
        }
    }

    String parseReply(String json) {
        JSONObject obj = JSON.parseObject(json);
        JSONArray choices = obj.getJSONArray("choices");
        return choices.getJSONObject(0).getJSONObject("message").getString("content");
    }

    String buildBody(List<ChatMessage> messages) {
        JSONArray arr = new JSONArray();
        for (ChatMessage m : messages) {
            JSONObject o = new JSONObject();
            o.put("role", m.getRole());
            o.put("content", m.getContent());
            arr.add(o);
        }
        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("messages", arr);
        return body.toJSONString();
    }
}
