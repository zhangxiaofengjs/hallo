package com.hallo.api.system.user;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.hallo.api.common.dto.User;
import com.hallo.api.common.dto.request.UserRequest;
import com.hallo.api.common.enums.UserRoleType;
import com.hallo.api.system.user.dto.request.UpdateUseRequest;
import com.hallo.api.system.user.service.SystemUserService;
import com.hallo.fw.config.PasswordEncoder;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.context.UserCache;

class SystemUserServiceAdminTest {
  private SystemUserService service;

  @BeforeEach
  void setUp() {
    MockHttpServletRequest request = new MockHttpServletRequest();
    RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    service = new SystemUserService(
        mock(com.hallo.api.shared.repository.UserRepository.class),
        mock(PasswordEncoder.class),
        mock(com.hallo.api.shared.repository.UserGroupRepository.class),
        mock(com.hallo.api.shared.repository.UserFriendRepository.class),
        mock(com.hallo.api.components.ws.WsMessageSender.class),
        mock(UserCache.class));
  }

  @AfterEach
  void tearDown() {
    RequestContextHolder.resetRequestAttributes();
  }

  private void loginAs(UserRoleType role) {
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.setAttribute(SecurityContext.REQUEST_KEY_LOGIN_USER,
        new User().setId(2L).setUid("U2").setRole(role));
    RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
  }

  @Test
  void nonAdmin_rejectedOnAllAdminEndpoints() {
    loginAs(UserRoleType.USER);
    UserRequest userRequest = new UserRequest();
    userRequest.setUid("U9");
    assertThrows(Exception.class, () -> service.getUserList(""));
    assertThrows(Exception.class, () -> service.addUser(new UpdateUseRequest()));
    assertThrows(Exception.class, () -> service.updateUser(new UpdateUseRequest()));
    assertThrows(Exception.class, () -> service.resetPassword("U9"));
    assertThrows(Exception.class, () -> service.deleteUser(userRequest));
    assertThrows(Exception.class, () -> service.restoreUser(userRequest));
  }
}
