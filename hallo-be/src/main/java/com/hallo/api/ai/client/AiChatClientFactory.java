package com.hallo.api.ai.client;

import java.util.concurrent.ConcurrentHashMap;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.hallo.fw.config.system.AiConfig;
import com.hallo.api.ai.tool.AiToolRegistry;

import lombok.RequiredArgsConstructor;

/**
 * AI 聊天客户端工厂：按 ai.* 配置编程式构建 OpenAI 兼容 ChatClient 并缓存。
 *
 * <p>不用 Spring AI 自动配置（不在 application.yml 写 spring.ai.*），全部在运行时
 * 按 t_system_config 动态构建；配置修改后由 {@link #invalidate()} 清缓存实现热更新。
 * 指纹 = baseUrl|apiKey|model，任一变化都会重新构建。未启用或 base-url 空白返回 null。
 *
 * @author zhangxiaofeng
 */
@Component
@RequiredArgsConstructor
public class AiChatClientFactory {

  private final AiConfig aiConfig;
  private final AiToolRegistry aiToolRegistry;

  // 配置指纹（baseUrl|apiKey|model）→ ChatClient 缓存。当前系统只有一套 ai.* 配置，
  // 实际至多一个条目；配置热更新时由 SystemConfigService 调 invalidate() 清空后按新指纹重建
  private final ConcurrentHashMap<String, ChatClient> cache = new ConcurrentHashMap<>();

  /**
   * 获取当前配置对应的 ChatClient（未启用时返回 null）
   */
  public ChatClient getChatClient() {
    if (!aiConfig.isEnabled()) {
      return null;
    }
    String baseUrl = aiConfig.getBaseUrl();
    if (baseUrl.isBlank()) {
      return null;
    }
    String fingerprint = baseUrl + "|" + aiConfig.getApiKey() + "|" + aiConfig.getModel();
    return cache.computeIfAbsent(fingerprint, ignore -> buildClient(baseUrl));
  }

  /**
   * 清空缓存：ai.* 配置热更新后调用，下次请求按新配置重建
   */
  public void invalidate() {
    cache.clear();
  }

  private ChatClient buildClient(String baseUrl) {
    aiToolRegistry.refresh();
    SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
    // 秒→毫秒时防止极端配置值溢出成负数；上限取 Integer.MAX_VALUE
    long timeoutSeconds = aiConfig.getTimeoutSeconds();
    long timeoutMs = Math.min(timeoutSeconds * 1000L, Integer.MAX_VALUE);
    requestFactory.setConnectTimeout((int) timeoutMs);
    requestFactory.setReadTimeout((int) timeoutMs);
    RestClient.Builder restClientBuilder = RestClient.builder().requestFactory(requestFactory);

    OpenAiApi openAiApi = new OpenAiApi.Builder()
        .baseUrl(baseUrl)
        .apiKey(aiConfig.getApiKey())
        .restClientBuilder(restClientBuilder)
        .build();
    OpenAiChatModel chatModel = OpenAiChatModel.builder()
        .openAiApi(openAiApi)
        .defaultOptions(OpenAiChatOptions.builder().model(aiConfig.getModel()).build())
        .build();
    return ChatClient.builder(chatModel)
        .defaultToolCallbacks(aiToolRegistry.getTools())
        .build();
  }

}