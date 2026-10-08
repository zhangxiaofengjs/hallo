package com.hallo.api.space;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;

import com.hallo.api.common.dto.User;
import com.hallo.fw.config.interceptor.JwtHandshakeInterceptor;
import com.hallo.fw.config.interceptor.StompAuthChannelInterceptor;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.context.SpaceScope;

class SpaceWsScopeTest {

  private User user;
  private Map<String, Object> sessionAttributes;
  private SpaceScope scope1;

  @BeforeEach
  void setUp() {
    user = new User().setId(1L).setUid("U1");
    scope1 = new SpaceScope(10L, "S1");
    sessionAttributes = new HashMap<>();
    sessionAttributes.put(JwtHandshakeInterceptor.SESSION_KEY_USER, user);
    sessionAttributes.put(JwtHandshakeInterceptor.SESSION_KEY_SPACE_SCOPE, scope1);
  }

  @AfterEach
  void tearDown() {
    SpaceContext.clear();
  }

  private Message<String> stompMessage() {
    StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SEND);
    accessor.setSessionAttributes(sessionAttributes);
    accessor.setLeaveMutable(true);
    return MessageBuilder.createMessage("hello", accessor.getMessageHeaders());
  }

  @Test
  void beforeHandle_setsSpaceContextFromSessionAttributes() {
    StompAuthChannelInterceptor interceptor = new StompAuthChannelInterceptor();
    interceptor.beforeHandle(stompMessage(), null, null);
    assertEquals(scope1, SpaceContext.current());
  }

  @Test
  void afterMessageHandled_clearsSpaceContext() {
    StompAuthChannelInterceptor interceptor = new StompAuthChannelInterceptor();
    interceptor.beforeHandle(stompMessage(), null, null);
    interceptor.afterMessageHandled(stompMessage(), null, null, null);
    assertNull(SpaceContext.current());
  }

  @Test
  void afterSendCompletion_clearsSpaceContext() {
    StompAuthChannelInterceptor interceptor = new StompAuthChannelInterceptor();
    interceptor.beforeHandle(stompMessage(), null, null);
    interceptor.afterSendCompletion(stompMessage(), null, true, null);
    assertNull(SpaceContext.current());
  }
}
