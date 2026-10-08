package com.hallo.api.user;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.InputStream;
import java.util.List;

import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.UserRoleType;
import com.hallo.api.common.enums.UserStatus;
import com.hallo.api.components.file.LocalFileStorageService;
import com.hallo.api.components.ws.WsMessageSender;
import com.hallo.api.shared.mapper.UserRepositoryMapper;
import com.hallo.api.shared.mapper.model.UserSpaceRepositoryModel;
import com.hallo.api.shared.mapper.parameter.UserRepositoryParam;
import com.hallo.api.shared.mapper.parameter.UserSpaceRepositoryParam;
import com.hallo.api.shared.repository.GroupRepository;
import com.hallo.api.shared.repository.UserFriendRepository;
import com.hallo.api.shared.repository.UserRepository;
import com.hallo.api.shared.repository.UserSpaceRepository;
import com.hallo.api.user.mapper.GroupMessageInfoMapper;
import com.hallo.api.user.mapper.UserFriendMapper;
import com.hallo.api.user.mapper.UserGroupMapper;
import com.hallo.api.user.mapper.UserMessageInfoMapper;
import com.hallo.api.user.service.UserService;
import com.hallo.fw.config.PasswordEncoder;
import com.hallo.fw.config.system.FileConfig;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.context.SpaceScope;
import com.hallo.fw.context.UserCache;

class ContactSpaceFilterTest {
  private static final int SPACE_ID = 10;
  private static final String SPACE_UID = "S1";
  private static final long LOGIN_USER_ID = 1L;

  private UserRepositoryMapper mapper;
  private UserSpaceRepository userSpaceRepository;
  private UserService userService;

  @BeforeEach
  void setUp() {
    mapper = mock(UserRepositoryMapper.class);
    when(mapper.getUserList(any())).thenReturn(List.of());
    UserRepository userRepository = new UserRepository(mapper);
    userSpaceRepository = mock(UserSpaceRepository.class);
    when(userSpaceRepository.getList(any())).thenReturn(List.of(
        new UserSpaceRepositoryModel().setUserId(1L).setSpaceId((long) SPACE_ID),
        new UserSpaceRepositoryModel().setUserId(2L).setSpaceId((long) SPACE_ID)));
    userService = new UserService(userRepository, mock(UserCache.class), mock(LocalFileStorageService.class),
        mock(FileConfig.class), mock(PasswordEncoder.class), mock(UserGroupMapper.class),
        mock(GroupRepository.class),
        mock(UserFriendMapper.class), mock(UserFriendRepository.class), mock(UserMessageInfoMapper.class),
        mock(GroupMessageInfoMapper.class), mock(WsMessageSender.class), userSpaceRepository);
  }

  @AfterEach
  void tearDown() {
    SpaceContext.clear();
    RequestContextHolder.resetRequestAttributes();
  }

  private void loginAs() {
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.setAttribute(SecurityContext.REQUEST_KEY_LOGIN_USER,
        new User().setId(LOGIN_USER_ID).setUid("U1").setRole(UserRoleType.USER));
    RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    SpaceContext.set(new SpaceScope((long) SPACE_ID, SPACE_UID));
  }

  @Test
  void getAllUsers_filtersBySpaceMembers() {
    loginAs();
    userService.getAllUsers(null);

    ArgumentCaptor<UserSpaceRepositoryParam> spaceCaptor = ArgumentCaptor.forClass(UserSpaceRepositoryParam.class);
    verify(userSpaceRepository).getList(spaceCaptor.capture());
    assertEquals(Long.valueOf(SPACE_ID), spaceCaptor.getValue().getSpaceId());

    ArgumentCaptor<UserRepositoryParam> captor = ArgumentCaptor.forClass(UserRepositoryParam.class);
    verify(mapper).getUserList(captor.capture());
    UserRepositoryParam param = captor.getValue();
    assertEquals(List.of(1L, 2L), param.getIds());
    assertEquals(Long.valueOf(LOGIN_USER_ID), param.getExcludeUserId());
    assertEquals(UserStatus.CANCELED.getValue(), param.getExcludeStatus());
  }

  /**
   * 空间无成员时直接返回空，不能退化成无 IN 条件的全表查询。
   */
  @Test
  void getAllUsers_returnsEmptyWhenSpaceHasNoMembers() {
    loginAs();
    when(userSpaceRepository.getList(any())).thenReturn(List.of());
    assertTrue(userService.getAllUsers(null).isEmpty());
    verify(mapper, never()).getUserList(any());
  }

  @Test
  void mapperXml_contactSelectIsSingleTable() throws Exception {
    Configuration configuration = new Configuration();
    try (InputStream in = getClass().getClassLoader()
        .getResourceAsStream("mapper/api/shared/UserRepositoryMapper.xml")) {
      new XMLMapperBuilder(in, configuration, "mapper/api/shared/UserRepositoryMapper.xml",
          configuration.getSqlFragments()).parse();
    }
    MappedStatement ms = configuration
        .getMappedStatement("com.hallo.api.shared.mapper.UserRepositoryMapper.getUserList");

    BoundSql sql = ms.getBoundSql(new UserRepositoryParam());
    assertFalse(sql.getSql().contains("JOIN"));
    assertFalse(sql.getSql().contains("t_user_space"));
  }
}
