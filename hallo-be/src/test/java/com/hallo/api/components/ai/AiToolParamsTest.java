package com.hallo.api.components.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.hallo.api.common.dto.User;
import com.hallo.fw.context.UserCache;

/**
 * 工具上下文只带 uid，邮箱这类资料在解析占位符时现查。
 */
class AiToolParamsTest {

  private UserCache userCache;
  private AiToolParams params;

  @BeforeEach
  void setUp() {
    userCache = mock(UserCache.class);
    params = new AiToolParams(userCache);
  }

  @Test
  void currentUserMail_resolvedFromCallerUid() {
    when(userCache.getUser("U3")).thenReturn(new User().setUid("U3").setMail("u3@example.com"));

    Object mail = params.resolveReserved("__CURRENT_USER_MAIL__",
        Map.of(AiToolContext.USER_UID, "U3"));

    assertEquals("u3@example.com", mail);
  }

  @Test
  void currentUserMail_missingUser_returnsEmpty() {
    assertEquals("", params.resolveReserved("__CURRENT_USER_MAIL__", Map.of()));
    assertEquals("", params.resolveReserved("__CURRENT_USER_MAIL__",
        Map.of(AiToolContext.USER_UID, "nobody")));
  }

  @Test
  void now_isToday() {
    assertEquals(LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE),
        params.resolveReserved("__NOW__", Map.of()));
  }

  @Test
  void applyDefaults_fillsReservedPlaceholder() {
    when(userCache.getUser("U3")).thenReturn(new User().setUid("U3").setMail("u3@example.com"));
    AiToolRegistry.ParamConfig mailParam = new AiToolRegistry.ParamConfig();
    mailParam.setName("email");
    mailParam.setDefaultValue("${__CURRENT_USER_MAIL__}");

    Map<String, Object> filled = params.applyDefaults(List.of(mailParam), Map.of(),
        Map.of(AiToolContext.USER_UID, "U3"));

    assertEquals("u3@example.com", filled.get("email"));
  }

  /** 模型给了值就不覆盖 */
  @Test
  void applyDefaults_keepsModelValue() {
    AiToolRegistry.ParamConfig param = new AiToolRegistry.ParamConfig();
    param.setName("email");
    param.setDefaultValue("${__CURRENT_USER_MAIL__}");

    Map<String, Object> filled = params.applyDefaults(List.of(param), Map.of("email", "given@x.com"),
        Map.of());

    assertEquals("given@x.com", filled.get("email"));
    assertNull(params.resolveReserved("__UNKNOWN__", Map.of()));
  }
}
