package com.hallo.api.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.hallo.api.auth.dto.request.RegisterRequest;
import com.hallo.api.auth.service.RegisterService;
import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.SpaceRoleType;
import com.hallo.api.common.enums.SystemConfigKey;
import com.hallo.api.common.enums.UserType;
import com.hallo.api.components.bot.HalloBotMessageSender;
import com.hallo.api.shared.mapper.model.SpaceRepositoryModel;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.shared.mapper.model.UserSpaceRepositoryModel;
import com.hallo.api.shared.repository.SpaceRepository;
import com.hallo.api.shared.repository.SystemConfigRepository;
import com.hallo.api.shared.repository.UserFriendRepository;
import com.hallo.api.shared.repository.UserRepository;
import com.hallo.api.shared.repository.UserSpaceRepository;
import com.hallo.fw.config.PasswordEncoder;
import com.hallo.fw.context.UserCache;

class RegisterServiceInviteTest {

  private static final long NEW_USER_ID = 100L;
  private static final long SPACE_ID = 7L;
  private static final long BOT_ID = 99L;
  private static final String SPACE_UID = "S7";

  private UserRepository userRepository;
  private SystemConfigRepository systemConfigRepository;
  private SpaceRepository spaceRepository;
  private UserSpaceRepository userSpaceRepository;
  private UserFriendRepository userFriendRepository;
  private HalloBotMessageSender halloBotMessageSender;
  private UserCache userCache;
  private RegisterService service;

  @BeforeEach
  void setUp() {
    userRepository = mock(UserRepository.class);
    systemConfigRepository = mock(SystemConfigRepository.class);
    spaceRepository = mock(SpaceRepository.class);
    userSpaceRepository = mock(UserSpaceRepository.class);
    userFriendRepository = mock(UserFriendRepository.class);
    halloBotMessageSender = mock(HalloBotMessageSender.class);
    userCache = mock(UserCache.class);

    PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    when(passwordEncoder.encode(anyString())).thenReturn("encoded");
    when(systemConfigRepository.getValue(SystemConfigKey.REGISTER_ALLOW.getKey(), false))
        .thenReturn(true);
    when(userRepository.getUserByAccount(anyString())).thenReturn(null);
    doAnswer(invocation -> {
      invocation.getArgument(0, UserRepositoryModel.class).setId(NEW_USER_ID);
      return null;
    }).when(userRepository).add(any(UserRepositoryModel.class));

    service = new RegisterService(userRepository, systemConfigRepository, passwordEncoder,
        spaceRepository, userSpaceRepository, userFriendRepository, halloBotMessageSender,
        userCache);
  }

  private RegisterRequest request(String inviteCode) {
    RegisterRequest request = new RegisterRequest();
    request.setAccount("newuser");
    request.setNickname("新用户");
    request.setPassword("123456");
    request.setMail("new@example.com");
    request.setSpaceInviteCode(inviteCode);
    return request;
  }

  private SpaceRepositoryModel space() {
    SpaceRepositoryModel space = new SpaceRepositoryModel();
    space.setId(SPACE_ID);
    space.setUid(SPACE_UID);
    space.setName("测试空间");
    space.setLocked(false);
    space.setInviteCode("ABC123");
    space.setInviteExpiresTime(LocalDateTime.now().plusDays(7));
    return space;
  }

  private UserSpaceRepositoryModel member(long userId, SpaceRoleType role) {
    return new UserSpaceRepositoryModel().setUserId(userId).setSpaceId(SPACE_ID).setRole(role);
  }

  @Test
  void registerWithInvite_joinsSpaceAsMember_addsBotFriend_andNotifiesOwnerAndAdmins() {
    SpaceRepositoryModel space = space();
    when(spaceRepository.getSpaceByInviteCode("ABC123")).thenReturn(space);
    when(userCache.getHalloBot()).thenReturn(new User().setId(BOT_ID).setUid("BOT"));
    when(userSpaceRepository.getList(any())).thenReturn(List.of(
        member(1L, SpaceRoleType.OWNER),
        member(2L, SpaceRoleType.ADMIN),
        member(3L, SpaceRoleType.MEMBER)));

    service.register(request("ABC123"));

    ArgumentCaptor<UserSpaceRepositoryModel> inserted =
        ArgumentCaptor.forClass(UserSpaceRepositoryModel.class);
    verify(userSpaceRepository).insert(inserted.capture());
    assertEquals(NEW_USER_ID, inserted.getValue().getUserId());
    assertEquals(SPACE_ID, inserted.getValue().getSpaceId());
    assertEquals(SpaceRoleType.MEMBER, inserted.getValue().getRole());

    verify(userFriendRepository).add(NEW_USER_ID, BOT_ID, SPACE_ID);
    verify(userFriendRepository).add(BOT_ID, NEW_USER_ID, SPACE_ID);

    verify(halloBotMessageSender).send(eq(UserType.USER), eq(1L), anyString());
    verify(halloBotMessageSender).send(eq(UserType.USER), eq(2L), anyString());
    verify(halloBotMessageSender, never()).send(eq(UserType.USER), eq(3L), anyString());
  }

  @Test
  void registerWithUnknownInvite_fails() {
    when(spaceRepository.getSpaceByInviteCode("BADCODE")).thenReturn(null);

    assertThrows(Exception.class, () -> service.register(request("BADCODE")));
    verify(userSpaceRepository, never()).insert(any());
  }

  @Test
  void registerWithExpiredInvite_fails() {
    SpaceRepositoryModel space = space();
    space.setInviteExpiresTime(LocalDateTime.now().minusMinutes(1));
    when(spaceRepository.getSpaceByInviteCode("ABC123")).thenReturn(space);

    assertThrows(Exception.class, () -> service.register(request("ABC123")));
    verify(userSpaceRepository, never()).insert(any());
  }
}
