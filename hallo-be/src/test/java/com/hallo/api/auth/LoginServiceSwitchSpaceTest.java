package com.hallo.api.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.hallo.api.auth.service.LoginService;
import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.UserRoleType;
import com.hallo.api.shared.repository.GroupMessageRepository;
import com.hallo.api.shared.repository.SpaceRepository;
import com.hallo.api.shared.repository.UserGroupRepository;
import com.hallo.api.shared.repository.UserMessageRepository;
import com.hallo.api.shared.repository.UserRepository;
import com.hallo.api.shared.repository.UserSpaceRepository;
import com.hallo.api.auth.dto.request.SwitchSpaceRequest;
import com.hallo.fw.config.JwtUtil;
import com.hallo.fw.config.PasswordEncoder;
import com.hallo.fw.config.interceptor.JwtHandshakeInterceptor;
import com.hallo.fw.config.websocket.UserPresenceTracker;
import com.hallo.fw.config.websocket.UserSessionRegistry;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.context.SpaceScope;
import com.hallo.fw.context.UserCache;
import com.hallo.fw.exception.BizException;

class LoginServiceSwitchSpaceTest {
  private static final long SPACE_ID = 20L;
  private static final String SPACE_UID = "S2";
  private static final String SESSION_ID = "sess-1";

  private UserCache userCache;
  private SpaceRepository spaceRepository;
  private UserSpaceRepository userSpaceRepository;
  private UserSessionRegistry sessionRegistry;
  private UserPresenceTracker presenceTracker;
  private LoginService loginService;

  @BeforeEach
  void setUp() {
    userCache = mock(UserCache.class);
    when(userCache.getUser("U1")).thenReturn(new User().setId(1L).setUid("U1"));
    spaceRepository = mock(SpaceRepository.class);
    when(spaceRepository.requireSpaceId(SPACE_UID)).thenReturn(SPACE_ID);
    userSpaceRepository = mock(UserSpaceRepository.class);
    when(userSpaceRepository.getList(any())).thenReturn(List.of());
    sessionRegistry = mock(UserSessionRegistry.class);
    presenceTracker = mock(UserPresenceTracker.class);
    loginService = new LoginService(mock(UserRepository.class), mock(PasswordEncoder.class),
        mock(JwtUtil.class), userCache, spaceRepository, userSpaceRepository, sessionRegistry,
        presenceTracker, mock(UserMessageRepository.class), mock(GroupMessageRepository.class),
        mock(UserGroupRepository.class));
  }

  @AfterEach
  void tearDown() {
    RequestContextHolder.resetRequestAttributes();
  }

  private void loginAs() {
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.setAttribute(SecurityContext.REQUEST_KEY_LOGIN_USER,
        new User().setId(1L).setUid("U1").setRole(UserRoleType.USER));
    RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
  }

  private SwitchSpaceRequest request(String wsSessionId) {
    SwitchSpaceRequest request = new SwitchSpaceRequest();
    request.setSpaceUid(SPACE_UID);
    request.setWsSessionId(wsSessionId);
    return request;
  }

  @Test
  void switchSpace_flipsSessionWhenMember() {
    loginAs();
    when(userSpaceRepository.hasMember(1L, SPACE_ID)).thenReturn(true);
    Map<String, Object> attributes = new HashMap<>();
    when(sessionRegistry.sessionOfClient(SESSION_ID))
        .thenReturn(new UserSessionRegistry.ClientSession("stomp-sess-1", attributes));

    loginService.switchSpace(request(SESSION_ID));

    assertEquals(new SpaceScope(SPACE_ID, SPACE_UID),
        attributes.get(JwtHandshakeInterceptor.SESSION_KEY_SPACE_SCOPE));
    verify(presenceTracker).sessionMoved("U1", "stomp-sess-1", new SpaceScope(SPACE_ID, SPACE_UID));
  }

  @Test
  void switchSpace_throwsWhenNotMember() {
    loginAs();
    when(userSpaceRepository.hasMember(1L, SPACE_ID)).thenReturn(false);

    assertThrows(BizException.class, () -> loginService.switchSpace(request(SESSION_ID)));
    verify(presenceTracker, never()).sessionMoved(anyString(), anyString(), any());
  }

  @Test
  void switchSpace_skipsFlipWhenNoSessionId() {
    loginAs();
    when(userSpaceRepository.hasMember(1L, SPACE_ID)).thenReturn(true);

    loginService.switchSpace(request(null));

    verify(sessionRegistry, never()).sessionOfClient(anyString());
    verify(presenceTracker, never()).sessionMoved(anyString(), anyString(), any());
  }

  @Test
  void switchSpace_skipsFlipWhenSessionUnknown() {
    loginAs();
    when(userSpaceRepository.hasMember(1L, SPACE_ID)).thenReturn(true);
    when(sessionRegistry.sessionOfClient(SESSION_ID)).thenReturn(null);

    loginService.switchSpace(request(SESSION_ID));

    verify(presenceTracker, never()).sessionMoved(anyString(), anyString(), any());
  }

  @Test
  void switchSpace_skipsFlipWhenAttributesMissing() {
    loginAs();
    when(userSpaceRepository.hasMember(1L, SPACE_ID)).thenReturn(true);
    when(sessionRegistry.sessionOfClient(SESSION_ID))
        .thenReturn(new UserSessionRegistry.ClientSession("stomp-sess-1", null));

    loginService.switchSpace(request(SESSION_ID));

    verify(presenceTracker, never()).sessionMoved(anyString(), anyString(), any());
  }
}
