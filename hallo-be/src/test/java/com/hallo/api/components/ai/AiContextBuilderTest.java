package com.hallo.api.components.ai;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * 系统提示词里的「现在是」要按客户端时区算，否则跨时区会差一天。
 */
class AiContextBuilderTest {

  @Test
  void buildSystemPrompt_usesClientTimeZone() {
    String prompt = AiContextBuilder.buildSystemPrompt("", "Asia/Tokyo");

    assertTrue(prompt.contains("现在是"));
    assertTrue(prompt.contains("Asia/Tokyo"));
  }

  @Test
  void buildSystemPrompt_blankOrInvalidZone_fallsBackToServer() {
    String blank = AiContextBuilder.buildSystemPrompt("角色设定", "");
    String invalid = AiContextBuilder.buildSystemPrompt("角色设定", "Not/AZone");

    // 提示词照常保留，只是时区退回服务器默认
    assertTrue(blank.startsWith("角色设定"));
    assertTrue(blank.contains("现在是"));
    assertTrue(invalid.contains("现在是"));
    assertFalse(invalid.contains("Not/AZone"));
  }
}
