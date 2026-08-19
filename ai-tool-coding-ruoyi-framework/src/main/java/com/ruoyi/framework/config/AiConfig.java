package com.ruoyi.framework.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import com.ruoyi.system.service.ai.AiChatClient;
import com.ruoyi.system.service.ai.HttpAiChatClient;
import com.ruoyi.system.service.ai.MockChatClient;

/**
 * AI 客户端装配:有 api-key 用 HttpAiChatClient(智谱 GLM),无 key 降级 MockChatClient。
 */
@Configuration
public class AiConfig {

    @Value("${ai.chat.base-url:https://open.bigmodel.cn/api/paas/v4/}")
    private String baseUrl;

    @Value("${ai.chat.api-key:}")
    private String apiKey;

    @Value("${ai.chat.model:glm-5.2}")
    private String model;

    AiChatClient buildClient() {
        if (apiKey == null || apiKey.isEmpty()) {
            return new MockChatClient("AI 未配置 api-key,请设置环境变量 ZHIPU_API_KEY 后重启。");
        }
        return new HttpAiChatClient(baseUrl, apiKey, model);
    }

    @Bean
    public AiChatClient aiChatClient() {
        return buildClient();
    }
}
