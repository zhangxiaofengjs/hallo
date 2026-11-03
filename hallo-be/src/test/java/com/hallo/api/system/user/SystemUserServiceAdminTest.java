package com.hallo.api.system.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.hallo.api.common.dto.User;
import com.hallo.api.common.dto.request.UserRequest;
import com.hallo.api.common.enums.SpaceRoleType;
import com.hallo.api.common.enums.UserRoleType;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.shared.mapper.model.UserSpaceRepositoryModel;
import com.hallo.api.shared.repository.SpaceRepository;
import com.hallo.api.shared.repository.UserFriendRepository;
import com.hallo.api.shared.repository.UserGroupRepository;
import com.hallo.api.shared.repository.UserRepository;
import com.hallo.api.shared.repository.UserSpaceRepository;
import com.hallo.api.system.user.dto.request.UpdateUseRequest;
import com.hallo.api.system.user.service.SystemUserService;
import com.hallo.fw.config.PasswordEncoder;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.context.UserCache;
import com.hallo.fw.exception.BizException;

class SystemUserServiceAdminTest {
  private SystemUserService service;
  private UserRepository userRepository;
  private PasswordEncoder passwordEncoder;
  private SpaceRepository spaceRepository;
  private UserSpaceRepository userSpaceRepository;

  @BeforeEach
  void setUp() {
    MockHttpServletRequest request = new MockHttpServletRequest();
    RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    userRepository = mock(UserRepository.class);
    passwordEncoder = mock(PasswordEncoder.class);
    spaceRepository = mock(SpaceRepository.class);
    userSpaceRepository = mock(UserSpaceRepository.class);
    service = new SystemUserService(
        userRepository,
        passwordEncoder,
        mock(UserGroupRepository.class),
        mock(UserFriendRepository.class),
        mock(com.hallo.api.components.ws.WsMessageSender.class),
        mock(UserCache.class),
        spaceRepository,
        userSpaceRepository);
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

  private UpdateUseRequest newRequest() {
    UpdateUseRequest req = new UpdateUseRequest();
    req.setAccount("newuser");
    req.setNickname("新用户");
    req.setRole(UserRoleType.USER);
    return req;
  }

  private void stubAccountAvailable() {
    when(userRepository.getUserList(any())).thenReturn(List.of());
  }

  private void stubIdBackfill(long id) {
    doAnswer(inv -> {
      ((UserRepositoryModel) inv.getArgument(0)).setId(id);
      return null;
    }).when(userRepository).add(any());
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

  @Test
  void addUser_generatesRandomPassword_andReturnsIt() {
    loginAs(UserRoleType.ADMIN);
    stubAccountAvailable();
    when(passwordEncoder.encode(anyString()))
        .thenAnswer(inv -> "ENCODED:" + inv.getArgument(0));

    String password = service.addUser(newRequest());

    assertThat(password).matches("[a-z0-9]{6}");
    ArgumentCaptor<UserRepositoryModel> captor = ArgumentCaptor.forClass(UserRepositoryModel.class);
    verify(userRepository).add(captor.capture());
    assertThat(captor.getValue().getPassword()).isEqualTo("ENCODED:" + password);
  }

  @Test
  void addUser_usesProvidedValidPassword() {
    loginAs(UserRoleType.ADMIN);
    stubAccountAvailable();
    when(passwordEncoder.encode(anyString()))
        .thenAnswer(inv -> "ENCODED:" + inv.getArgument(0));

    UpdateUseRequest req = newRequest();
    req.setPassword("abc123");

    String password = service.addUser(req);

    assertThat(password).isEqualTo("abc123");
    ArgumentCaptor<UserRepositoryModel> captor = ArgumentCaptor.forClass(UserRepositoryModel.class);
    verify(userRepository).add(captor.capture());
    assertThat(captor.getValue().getPassword()).isEqualTo("ENCODED:abc123");
  }

  @Test
  void addUser_rejectsInvalidProvidedPassword() {
    loginAs(UserRoleType.ADMIN);
    stubAccountAvailable();

    UpdateUseRequest req = newRequest();
    req.setPassword("ABC");

    assertThrows(BizException.class, () -> service.addUser(req));
  }

  @Test
  void addUser_addsNewUserToSelectedSpaces_asMember() {
    loginAs(UserRoleType.ADMIN);
    stubAccountAvailable();
    when(passwordEncoder.encode(anyString())).thenReturn("HASH");
    stubIdBackfill(999L);
    when(spaceRepository.requireSpaceId("S1")).thenReturn(100L);
    when(spaceRepository.requireSpaceId("S2")).thenReturn(200L);

    UpdateUseRequest req = newRequest();
    req.setSpaceUids(List.of("S1", "S2"));
    service.addUser(req);

    ArgumentCaptor<UserSpaceRepositoryModel> captor = ArgumentCaptor.forClass(UserSpaceRepositoryModel.class);
    verify(userSpaceRepository, times(2)).insert(captor.capture());
    List<UserSpaceRepositoryModel> inserted = captor.getAllValues();
    assertThat(inserted).extracting(UserSpaceRepositoryModel::getSpaceId)
        .containsExactlyInAnyOrder(100L, 200L);
    assertThat(inserted).allMatch(m -> m.getUserId().equals(999L) && m.getRole() == SpaceRoleType.MEMBER);
  }

  @Test
  void addUser_throwsWhenSelectedSpaceMissing() {
    loginAs(UserRoleType.ADMIN);
    stubAccountAvailable();
    when(spaceRepository.requireSpaceId("S404")).thenThrow(new BizException("空间不存在:S404"));

    UpdateUseRequest req = newRequest();
    req.setSpaceUids(List.of("S404"));

    assertThrows(BizException.class, () -> service.addUser(req));
  }

  @Test
  void addUser_deduplicatesRepeatedSpaceUids() {
    loginAs(UserRoleType.ADMIN);
    stubAccountAvailable();
    when(passwordEncoder.encode(anyString())).thenReturn("HASH");
    when(spaceRepository.requireSpaceId("S1")).thenReturn(100L);

    UpdateUseRequest req = newRequest();
    req.setSpaceUids(List.of("S1", "S1"));
    service.addUser(req);

    verify(userSpaceRepository, times(1)).insert(any());
  }

  @Test
  void addUser_skipsEmptyOrNullSpaceUids() {
    loginAs(UserRoleType.ADMIN);
    stubAccountAvailable();
    when(passwordEncoder.encode(anyString())).thenReturn("HASH");
    when(spaceRepository.requireSpaceId("S1")).thenReturn(100L);

    UpdateUseRequest req = newRequest();
    req.setSpaceUids(Arrays.asList(null, "", "S1"));
    service.addUser(req);

    verify(userSpaceRepository, times(1)).insert(any());
    verify(spaceRepository, never()).requireSpaceId(null);
    verify(spaceRepository, never()).requireSpaceId("");
  }

  @Test
  void addUser_withoutSpaces_doesNotInsertMembership() {
    loginAs(UserRoleType.ADMIN);
    stubAccountAvailable();
    when(passwordEncoder.encode(anyString())).thenReturn("HASH");

    service.addUser(newRequest());

    verify(userSpaceRepository, never()).insert(any());
  }

  @Test
  void addUser_trimsProvidedPassword() {
    loginAs(UserRoleType.ADMIN);
    stubAccountAvailable();
    when(passwordEncoder.encode(anyString()))
        .thenAnswer(inv -> "ENCODED:" + inv.getArgument(0));

    UpdateUseRequest req = newRequest();
    req.setPassword(" abc123 ");

    String password = service.addUser(req);

    assertThat(password).isEqualTo("abc123");
    ArgumentCaptor<UserRepositoryModel> captor = ArgumentCaptor.forClass(UserRepositoryModel.class);
    verify(userRepository).add(captor.capture());
    assertThat(captor.getValue().getPassword()).isEqualTo("ENCODED:abc123");
  }

  @Test
  void addUser_rejectsWrongLengthPassword() {
    loginAs(UserRoleType.ADMIN);
    stubAccountAvailable();

    UpdateUseRequest req = newRequest();
    req.setPassword("abc12");

    assertThrows(BizException.class, () -> service.addUser(req));
  }
}
