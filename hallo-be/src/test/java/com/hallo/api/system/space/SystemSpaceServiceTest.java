package com.hallo.api.system.space;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.hallo.api.common.constants.HalloConstants;
import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.SpaceRoleType;
import com.hallo.api.common.enums.SystemConfigKey;
import com.hallo.api.common.enums.UserRoleType;
import com.hallo.api.components.space.SpaceCache;
import com.hallo.api.components.ws.WsMessageSender;
import com.hallo.api.shared.mapper.model.SpaceRepositoryModel;
import com.hallo.api.shared.mapper.model.UserSpaceRepositoryModel;
import com.hallo.api.shared.repository.SpaceRepository;
import com.hallo.api.shared.repository.SystemConfigRepository;
import com.hallo.api.shared.repository.UserRepository;
import com.hallo.api.shared.repository.UserSpaceRepository;
import com.hallo.api.system.space.dto.request.SystemSpaceCreateRequest;
import com.hallo.api.system.space.dto.request.SystemSpaceInviteCodeRequest;
import com.hallo.api.system.space.dto.request.SystemSpaceMemberRequest;
import com.hallo.api.system.space.dto.request.SystemSpaceTransferRequest;
import com.hallo.api.system.space.dto.request.SystemSpaceUpdateRequest;
import com.hallo.api.system.space.dto.response.SystemSpaceResponse;
import com.hallo.api.system.space.mapper.SystemSpaceMapper;
import com.hallo.api.system.space.mapper.model.SystemSpaceMemberModel;
import com.hallo.api.system.space.mapper.parameter.SystemSpaceMemberParam;
import com.hallo.api.system.space.service.SystemSpaceService;
import com.hallo.fw.context.SecurityContext;

class SystemSpaceServiceTest {
  private SpaceRepository spaceRepository;
  private UserSpaceRepository userSpaceRepository;
  private UserRepository userRepository;
  private SpaceCache spaceCache;
  private SystemSpaceMapper systemSpaceMapper;
  private SystemConfigRepository systemConfigRepository;
  private WsMessageSender wsMessageSender;
  private SystemSpaceService service;

  @BeforeEach
  void setUp() {
    MockHttpServletRequest request = new MockHttpServletRequest();
    RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    spaceRepository = mock(SpaceRepository.class);
    userSpaceRepository = mock(UserSpaceRepository.class);
    userRepository = mock(UserRepository.class);
    spaceCache = mock(SpaceCache.class);
    systemSpaceMapper = mock(SystemSpaceMapper.class);
    systemConfigRepository = mock(SystemConfigRepository.class);
    wsMessageSender = mock(WsMessageSender.class);
    // 生产环境 getValue 缺失时返回默认值；mock 需显式给出，避免拆箱 NPE
    when(systemConfigRepository.getValue(SystemConfigKey.SPACE_QUOTA_WARN_PERCENT.getKey(), 90))
        .thenReturn(90);
    when(systemConfigRepository.getValue(SystemConfigKey.SPACE_DEFAULT_QUOTA_BYTES.getKey(),
        10L * 1024 * 1024 * 1024)).thenReturn(10L * 1024 * 1024 * 1024);
    service = new SystemSpaceService(spaceRepository, userSpaceRepository, userRepository,
        spaceCache, systemSpaceMapper, systemConfigRepository, wsMessageSender);
  }

  @AfterEach
  void tearDown() {
    RequestContextHolder.resetRequestAttributes();
  }

  private void loginAs(long id, String uid, UserRoleType role) {
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.setAttribute(SecurityContext.REQUEST_KEY_LOGIN_USER,
        new User().setId(id).setUid(uid).setRole(role));
    RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
  }

  private SpaceRepositoryModel space(long id, String uid, String name) {
    SpaceRepositoryModel space = new SpaceRepositoryModel();
    space.setId(id);
    space.setUid(uid);
    space.setName(name);
    space.setQuotaBytes(10L);
    space.setUsedFileBytes(20L);
    space.setUsedDbBytes(30L);
    space.setLocked(false);
    return space;
  }

  private SystemSpaceMemberModel member(long userId, String userUid, SpaceRoleType role) {
    SystemSpaceMemberModel member = new SystemSpaceMemberModel();
    member.setUserId(userId);
    member.setUserUid(userUid);
    member.setRole(role);
    return member;
  }

  /** 操作者本人在空间里的角色：requireSystemOrSpaceAdmin / 管理员任命校验都从这里读 */
  private UserSpaceRepositoryModel callerMembership(long userId, long spaceId, SpaceRoleType role) {
    return new UserSpaceRepositoryModel()
        .setUserId(userId)
        .setSpaceId(spaceId)
        .setRole(role);
  }

  @Test
  void nonAdmin_cannotListSpaces() {
    loginAs(2L, "U2", UserRoleType.USER);
    assertThrows(Exception.class, () -> service.getSpaceList(""));
  }

  @Test
  void admin_listMapsQuotaUsageLockAndMemberCount() {
    loginAs(1L, "ADMIN", UserRoleType.ADMIN);
    when(spaceRepository.getList(any())).thenReturn(List.of(space(7L, "S7", "空间A")));
    when(systemSpaceMapper.countMembers(7L)).thenReturn(5);
    when(userSpaceRepository.getList(any())).thenReturn(new ArrayList<>());
    when(systemConfigRepository.getValue(SystemConfigKey.SPACE_QUOTA_WARN_PERCENT.getKey(), 90))
        .thenReturn(90);

    List<SystemSpaceResponse> result = service.getSpaceList("");

    assertEquals(1, result.size());
    SystemSpaceResponse first = result.get(0);
    assertEquals("S7", first.getSpaceUid());
    assertEquals(5, first.getMemberCount());
    assertEquals(10L, first.getQuotaBytes());
    assertEquals(20L, first.getUsedFileBytes());
    assertEquals(30L, first.getUsedDbBytes());
    // 用量 = 20 + 30 = 50，配额 10 → 500%
    assertEquals(500, first.getUsagePercent());
    assertEquals(true, first.getQuotaWarning());
    assertEquals(false, first.getLocked());
  }

  @Test
  void admin_listFallsBackToDefaultQuotaAndWarnThreshold() {
    loginAs(1L, "ADMIN", UserRoleType.ADMIN);
    SpaceRepositoryModel noQuota = space(8L, "S8", "空间B");
    noQuota.setQuotaBytes(null);
    noQuota.setUsedFileBytes(10L);
    noQuota.setUsedDbBytes(10L);
    when(spaceRepository.getList(any())).thenReturn(List.of(noQuota));
    when(systemSpaceMapper.countMembers(8L)).thenReturn(1);
    when(userSpaceRepository.getList(any())).thenReturn(new ArrayList<>());
    // 配额为空时按全局默认 100 字节计算，10+10 用量 → 20%，未达阈值
    when(systemConfigRepository.getValue(SystemConfigKey.SPACE_DEFAULT_QUOTA_BYTES.getKey(),
        10L * 1024 * 1024 * 1024)).thenReturn(100L);
    when(systemConfigRepository.getValue(SystemConfigKey.SPACE_QUOTA_WARN_PERCENT.getKey(), 90))
        .thenReturn(90);

    SystemSpaceResponse first = service.getSpaceList("").get(0);

    assertEquals(20, first.getUsagePercent());
    assertEquals(false, first.getQuotaWarning());
  }

  @Test
  void admin_updateSpaceWithLock_evictsLockCache() {
    loginAs(1L, "ADMIN", UserRoleType.ADMIN);
    when(spaceRepository.getSpace("S7")).thenReturn(space(7L, "S7", "空间A"));
    when(spaceCache.requireSpace("S7")).thenReturn(space(7L, "S7", "空间A"));
    SystemSpaceUpdateRequest request = new SystemSpaceUpdateRequest();
    request.setSpaceUid("S7");
    request.setName("新名");
    request.setLocked(true);

    service.updateSpace(request);

    verify(spaceRepository).update(any());
    verify(spaceCache).evictSpace("S7");
  }

  @Test
  void admin_lastOwnerCannotBeDemoted() {
    loginAs(1L, "ADMIN", UserRoleType.ADMIN);
    when(spaceRepository.getSpace("S7")).thenReturn(space(7L, "S7", "空间A"));
    when(spaceCache.requireSpace("S7")).thenReturn(space(7L, "S7", "空间A"));
    SystemSpaceMemberModel owner = new SystemSpaceMemberModel();
    owner.setUserId(9L);
    owner.setUserUid("U9");
    owner.setRole(SpaceRoleType.OWNER);
    when(systemSpaceMapper.getMembers(any(SystemSpaceMemberParam.class)))
        .thenReturn(List.of(owner));

    com.hallo.api.system.space.dto.request.SystemSpaceMemberRequest request =
        new com.hallo.api.system.space.dto.request.SystemSpaceMemberRequest();
    request.setSpaceUid("S7");
    request.setUserUid("U9");
    request.setRole(SpaceRoleType.MEMBER);

    assertThrows(Exception.class, () -> service.updateMemberRole(request));
  }

  @Test
  void spaceAdmin_cannotPromoteMemberToAdmin() {
    loginAs(2L, "U2", UserRoleType.USER);
    when(spaceCache.requireSpace("S7")).thenReturn(space(7L, "S7", "空间A"));
    when(userSpaceRepository.getList(any()))
        .thenReturn(List.of(callerMembership(2L, 7L, SpaceRoleType.ADMIN)));
    when(systemSpaceMapper.getMembers(any(SystemSpaceMemberParam.class)))
        .thenReturn(List.of(member(10L, "U10", SpaceRoleType.MEMBER)));

    SystemSpaceMemberRequest request = new SystemSpaceMemberRequest();
    request.setSpaceUid("S7");
    request.setUserUid("U10");
    request.setRole(SpaceRoleType.ADMIN);

    assertThrows(Exception.class, () -> service.updateMemberRole(request));
    verify(userSpaceRepository, never()).update(any());
  }

  @Test
  void spaceAdmin_cannotDemoteAnotherAdmin() {
    loginAs(2L, "U2", UserRoleType.USER);
    when(spaceCache.requireSpace("S7")).thenReturn(space(7L, "S7", "空间A"));
    when(userSpaceRepository.getList(any()))
        .thenReturn(List.of(callerMembership(2L, 7L, SpaceRoleType.ADMIN)));
    when(systemSpaceMapper.getMembers(any(SystemSpaceMemberParam.class)))
        .thenReturn(List.of(member(10L, "U10", SpaceRoleType.ADMIN)));

    SystemSpaceMemberRequest request = new SystemSpaceMemberRequest();
    request.setSpaceUid("S7");
    request.setUserUid("U10");
    request.setRole(SpaceRoleType.MEMBER);

    assertThrows(Exception.class, () -> service.updateMemberRole(request));
    verify(userSpaceRepository, never()).update(any());
  }

  @Test
  void spaceOwner_canPromoteMemberToAdmin() {
    loginAs(2L, "U2", UserRoleType.USER);
    when(spaceCache.requireSpace("S7")).thenReturn(space(7L, "S7", "空间A"));
    when(userSpaceRepository.getList(any()))
        .thenReturn(List.of(callerMembership(2L, 7L, SpaceRoleType.OWNER)));
    when(systemSpaceMapper.getMembers(any(SystemSpaceMemberParam.class)))
        .thenReturn(List.of(member(10L, "U10", SpaceRoleType.MEMBER)));

    SystemSpaceMemberRequest request = new SystemSpaceMemberRequest();
    request.setSpaceUid("S7");
    request.setUserUid("U10");
    request.setRole(SpaceRoleType.ADMIN);

    service.updateMemberRole(request);

    ArgumentCaptor<UserSpaceRepositoryModel> captor =
        ArgumentCaptor.forClass(UserSpaceRepositoryModel.class);
    verify(userSpaceRepository).update(captor.capture());
    assertEquals(SpaceRoleType.ADMIN, captor.getValue().getRole());
    assertEquals(10L, captor.getValue().getUserId());
  }

  @Test
  void systemAdmin_canPromoteMemberToAdmin() {
    loginAs(1L, "ADMIN", UserRoleType.ADMIN);
    when(spaceCache.requireSpace("S7")).thenReturn(space(7L, "S7", "空间A"));
    when(systemSpaceMapper.getMembers(any(SystemSpaceMemberParam.class)))
        .thenReturn(List.of(member(10L, "U10", SpaceRoleType.MEMBER)));

    SystemSpaceMemberRequest request = new SystemSpaceMemberRequest();
    request.setSpaceUid("S7");
    request.setUserUid("U10");
    request.setRole(SpaceRoleType.ADMIN);

    service.updateMemberRole(request);

    ArgumentCaptor<UserSpaceRepositoryModel> captor =
        ArgumentCaptor.forClass(UserSpaceRepositoryModel.class);
    verify(userSpaceRepository).update(captor.capture());
    assertEquals(SpaceRoleType.ADMIN, captor.getValue().getRole());
  }

  @Test
  void systemAdmin_canRemoveAdmin() {
    loginAs(1L, "ADMIN", UserRoleType.ADMIN);
    when(spaceCache.requireSpace("S7")).thenReturn(space(7L, "S7", "空间A"));
    when(systemSpaceMapper.getMembers(any(SystemSpaceMemberParam.class)))
        .thenReturn(List.of(member(10L, "U10", SpaceRoleType.ADMIN)));

    SystemSpaceMemberRequest request = new SystemSpaceMemberRequest();
    request.setSpaceUid("S7");
    request.setUserUid("U10");

    service.removeMember(request);

    verify(userSpaceRepository).delete(10L, 7L);
  }

  @Test
  void spaceAdmin_cannotRemoveAdmin() {
    loginAs(2L, "U2", UserRoleType.USER);
    when(spaceCache.requireSpace("S7")).thenReturn(space(7L, "S7", "空间A"));
    when(userSpaceRepository.getList(any()))
        .thenReturn(List.of(callerMembership(2L, 7L, SpaceRoleType.ADMIN)));
    when(systemSpaceMapper.getMembers(any(SystemSpaceMemberParam.class)))
        .thenReturn(List.of(member(10L, "U10", SpaceRoleType.ADMIN)));

    SystemSpaceMemberRequest request = new SystemSpaceMemberRequest();
    request.setSpaceUid("S7");
    request.setUserUid("U10");

    assertThrows(Exception.class, () -> service.removeMember(request));
    verify(userSpaceRepository, never()).delete(10L, 7L);
  }

  @Test
  void spaceOwner_canRemoveAdmin() {
    loginAs(2L, "U2", UserRoleType.USER);
    when(spaceCache.requireSpace("S7")).thenReturn(space(7L, "S7", "空间A"));
    when(userSpaceRepository.getList(any()))
        .thenReturn(List.of(callerMembership(2L, 7L, SpaceRoleType.OWNER)));
    when(systemSpaceMapper.getMembers(any(SystemSpaceMemberParam.class)))
        .thenReturn(List.of(member(10L, "U10", SpaceRoleType.ADMIN)));

    SystemSpaceMemberRequest request = new SystemSpaceMemberRequest();
    request.setSpaceUid("S7");
    request.setUserUid("U10");

    service.removeMember(request);

    verify(userSpaceRepository).delete(10L, 7L);
  }

  @Test
  void spaceAdmin_canRemoveNormalMember() {
    loginAs(2L, "U2", UserRoleType.USER);
    when(spaceCache.requireSpace("S7")).thenReturn(space(7L, "S7", "空间A"));
    when(userSpaceRepository.getList(any()))
        .thenReturn(List.of(callerMembership(2L, 7L, SpaceRoleType.ADMIN)));
    when(systemSpaceMapper.getMembers(any(SystemSpaceMemberParam.class)))
        .thenReturn(List.of(member(10L, "U10", SpaceRoleType.MEMBER)));

    SystemSpaceMemberRequest request = new SystemSpaceMemberRequest();
    request.setSpaceUid("S7");
    request.setUserUid("U10");

    service.removeMember(request);

    verify(userSpaceRepository).delete(10L, 7L);
  }

  @Test
  void createSpace_withoutQuota_fillsGlobalDefault() {
    loginAs(1L, "ADMIN", UserRoleType.ADMIN);
    when(systemConfigRepository.getValue(SystemConfigKey.SPACE_DEFAULT_QUOTA_BYTES.getKey(),
        10L * 1024 * 1024 * 1024)).thenReturn(999L);
    when(spaceRepository.insert(any())).thenReturn(7L);
    when(spaceRepository.getList(any())).thenReturn(List.of(space(7L, "S7", "新空间")));
    when(systemSpaceMapper.countMembers(7L)).thenReturn(0);
    when(userSpaceRepository.getList(any())).thenReturn(new ArrayList<>());
    SystemSpaceCreateRequest request = new SystemSpaceCreateRequest();
    request.setName("新空间");

    service.createSpace(request);

    ArgumentCaptor<SpaceRepositoryModel> captor = ArgumentCaptor.forClass(SpaceRepositoryModel.class);
    verify(spaceRepository).insert(captor.capture());
    assertEquals(999L, captor.getValue().getQuotaBytes());
  }

  @Test
  void createSpace_addsHallobotAsMember() {
    loginAs(1L, "ADMIN", UserRoleType.ADMIN);
    com.hallo.api.shared.mapper.model.UserRepositoryModel bot =
        new com.hallo.api.shared.mapper.model.UserRepositoryModel();
    bot.setId(5L);
    bot.setAccount(HalloConstants.SYSTEM_BOT_ACCOUNT);
    when(userRepository.getUserByAccount(HalloConstants.SYSTEM_BOT_ACCOUNT)).thenReturn(bot);
    when(spaceRepository.insert(any())).thenReturn(7L);
    when(spaceRepository.getList(any())).thenReturn(List.of(space(7L, "S7", "新空间")));
    when(systemSpaceMapper.countMembers(7L)).thenReturn(2);
    SystemSpaceCreateRequest request = new SystemSpaceCreateRequest();
    request.setName("新空间");

    service.createSpace(request);

    ArgumentCaptor<UserSpaceRepositoryModel> captor =
        ArgumentCaptor.forClass(UserSpaceRepositoryModel.class);
    verify(userSpaceRepository, times(2)).insert(captor.capture());
    assertTrue(captor.getAllValues().stream()
        .anyMatch(m -> m.getUserId().equals(5L) && m.getRole() == SpaceRoleType.MEMBER));
  }

  @Test
  void createSpace_withExplicitQuota_keepsIt() {
    loginAs(1L, "ADMIN", UserRoleType.ADMIN);
    when(spaceRepository.insert(any())).thenReturn(7L);
    when(spaceRepository.getList(any())).thenReturn(List.of(space(7L, "S7", "新空间")));
    when(systemSpaceMapper.countMembers(7L)).thenReturn(0);
    when(userSpaceRepository.getList(any())).thenReturn(new ArrayList<>());
    SystemSpaceCreateRequest request = new SystemSpaceCreateRequest();
    request.setName("新空间");
    request.setQuotaBytes(123L);

    service.createSpace(request);

    ArgumentCaptor<SpaceRepositoryModel> captor = ArgumentCaptor.forClass(SpaceRepositoryModel.class);
    verify(spaceRepository).insert(captor.capture());
    assertEquals(123L, captor.getValue().getQuotaBytes());
  }

  @Test
  void searchCandidates_excludesExistingMembers() {
    loginAs(1L, "ADMIN", UserRoleType.ADMIN);
    when(spaceRepository.getSpace("S7")).thenReturn(space(7L, "S7", "空间A"));
    when(spaceCache.requireSpace("S7")).thenReturn(space(7L, "S7", "空间A"));
    com.hallo.api.shared.mapper.model.UserRepositoryModel inSpace =
        new com.hallo.api.shared.mapper.model.UserRepositoryModel();
    inSpace.setId(9L);
    inSpace.setUid("U9");
    com.hallo.api.shared.mapper.model.UserRepositoryModel outsider =
        new com.hallo.api.shared.mapper.model.UserRepositoryModel();
    outsider.setId(10L);
    outsider.setUid("U10");
    when(userRepository.getUserList(any())).thenReturn(List.of(inSpace, outsider));
    when(userSpaceRepository.hasMember(9L, 7L)).thenReturn(true);
    when(userSpaceRepository.hasMember(10L, 7L)).thenReturn(false);

    var candidates = service.searchCandidates("S7", "");

    assertEquals(1, candidates.size());
    assertEquals("U10", candidates.get(0).getUserUid());
    assertTrue(true);
  }

  @Test
  void transferOwner_promotesTargetAndDemotesOldOwner() {
    loginAs(1L, "ADMIN", UserRoleType.ADMIN);
    when(spaceCache.requireSpace("S7")).thenReturn(space(7L, "S7", "空间A"));
    when(systemSpaceMapper.getMembers(any(SystemSpaceMemberParam.class)))
        .thenReturn(List.of(member(9L, "U9", SpaceRoleType.OWNER), member(10L, "U10", SpaceRoleType.ADMIN)));
    SystemSpaceTransferRequest request = new SystemSpaceTransferRequest();
    request.setSpaceUid("S7");
    request.setFromUserUid("U9");
    request.setToUserUid("U10");

    service.transferOwner(request);

    ArgumentCaptor<UserSpaceRepositoryModel> captor =
        ArgumentCaptor.forClass(UserSpaceRepositoryModel.class);
    verify(userSpaceRepository, times(2)).update(captor.capture());
    List<UserSpaceRepositoryModel> updates = captor.getAllValues();
    assertEquals(SpaceRoleType.OWNER, updates.get(0).getRole());
    assertEquals(10L, updates.get(0).getUserId());
    assertEquals(SpaceRoleType.ADMIN, updates.get(1).getRole());
    assertEquals(9L, updates.get(1).getUserId());
    verify(spaceCache).evictMembership("U9", "S7");
    verify(spaceCache).evictMembership("U10", "S7");
  }

  @Test
  void transferOwner_fromNotOwner_throws() {
    loginAs(1L, "ADMIN", UserRoleType.ADMIN);
    when(spaceCache.requireSpace("S7")).thenReturn(space(7L, "S7", "空间A"));
    when(systemSpaceMapper.getMembers(any(SystemSpaceMemberParam.class)))
        .thenReturn(List.of(member(9L, "U9", SpaceRoleType.ADMIN), member(10L, "U10", SpaceRoleType.MEMBER)));
    SystemSpaceTransferRequest request = new SystemSpaceTransferRequest();
    request.setSpaceUid("S7");
    request.setFromUserUid("U9");
    request.setToUserUid("U10");

    assertThrows(Exception.class, () -> service.transferOwner(request));
  }

  @Test
  void transferOwner_targetAlreadyOwner_throws() {    loginAs(1L, "ADMIN", UserRoleType.ADMIN);
    when(spaceCache.requireSpace("S7")).thenReturn(space(7L, "S7", "空间A"));
    when(systemSpaceMapper.getMembers(any(SystemSpaceMemberParam.class)))
        .thenReturn(List.of(member(9L, "U9", SpaceRoleType.OWNER), member(10L, "U10", SpaceRoleType.OWNER)));
    SystemSpaceTransferRequest request = new SystemSpaceTransferRequest();
    request.setSpaceUid("S7");
    request.setFromUserUid("U9");
    request.setToUserUid("U10");

    assertThrows(Exception.class, () -> service.transferOwner(request));
  }

  @Test
  void spaceAdmin_canReadOwnSpaceDetail() {
    loginAs(2L, "U2", UserRoleType.USER);
    SpaceRepositoryModel space = space(7L, "S7", "空间A");
    space.setQuotaBytes(1000L);
    space.setUsedFileBytes(200L);
    space.setUsedDbBytes(300L);
    when(spaceCache.requireSpace("S7")).thenReturn(space);
    when(userSpaceRepository.getList(any()))
        .thenReturn(List.of(callerMembership(2L, 7L, SpaceRoleType.ADMIN)));
    when(systemSpaceMapper.countMembers(7L)).thenReturn(3);

    SystemSpaceResponse detail = service.getSpaceDetail("S7");

    assertEquals("空间A", detail.getName());
    assertEquals(1000L, detail.getQuotaBytes());
    assertEquals(1000L, detail.getEffectiveQuotaBytes());
    assertEquals(500L, detail.getUsedBytes());
    assertEquals(50, detail.getUsagePercent());
    assertEquals(false, detail.getQuotaWarning());
    assertEquals(3, detail.getMemberCount());
    assertEquals(SpaceRoleType.ADMIN, detail.getMyRole());
  }

  @Test
  void plainMember_cannotReadSpaceDetail() {
    loginAs(3L, "U3", UserRoleType.USER);
    when(spaceCache.requireSpace("S7")).thenReturn(space(7L, "S7", "空间A"));
    when(userSpaceRepository.getList(any()))
        .thenReturn(List.of(callerMembership(3L, 7L, SpaceRoleType.MEMBER)));

    assertThrows(Exception.class, () -> service.getSpaceDetail("S7"));
  }

  @Test
  void spaceDetail_withoutQuota_usesGlobalDefault() {
    loginAs(1L, "ADMIN", UserRoleType.ADMIN);
    SpaceRepositoryModel space = space(7L, "S7", "空间A");
    space.setQuotaBytes(null);
    space.setUsedFileBytes(5L * 1024 * 1024 * 1024);
    space.setUsedDbBytes(0L);
    when(spaceCache.requireSpace("S7")).thenReturn(space);

    SystemSpaceResponse detail = service.getSpaceDetail("S7");

    assertEquals(10L * 1024 * 1024 * 1024, detail.getEffectiveQuotaBytes());
    assertEquals(50, detail.getUsagePercent());
  }

  @Test
  void admin_canGenerateInviteCode_withDefaultSevenDays() {
    loginAs(1L, "ADMIN", UserRoleType.ADMIN);
    SpaceRepositoryModel space = space(7L, "S7", "空间A");
    when(spaceCache.requireSpace("S7")).thenReturn(space);
    when(spaceRepository.getSpaceByInviteCode(any())).thenReturn(null);
    when(systemSpaceMapper.countMembers(7L)).thenReturn(1);

    SystemSpaceInviteCodeRequest request = new SystemSpaceInviteCodeRequest();
    request.setSpaceUid("S7");

    SystemSpaceResponse detail = service.generateInviteCode(request);

    assertNotNull(detail.getInviteCode());
    assertEquals(6, detail.getInviteCode().length());
    // 默认 7 天有效期
    assertNotNull(detail.getInviteExpiresTime());
    assertTrue(detail.getInviteExpiresTime().isAfter(LocalDateTime.now().plusDays(6)));
    verify(spaceRepository).update(any());
    verify(spaceCache).evictSpace("S7");
  }

  @Test
  void spaceAdmin_canGenerateInviteCode() {
    loginAs(2L, "U2", UserRoleType.USER);
    SpaceRepositoryModel space = space(7L, "S7", "空间A");
    when(spaceCache.requireSpace("S7")).thenReturn(space);
    when(userSpaceRepository.getList(any()))
        .thenReturn(List.of(callerMembership(2L, 7L, SpaceRoleType.ADMIN)));
    when(spaceRepository.getSpaceByInviteCode(any())).thenReturn(null);
    when(systemSpaceMapper.countMembers(7L)).thenReturn(1);

    SystemSpaceInviteCodeRequest request = new SystemSpaceInviteCodeRequest();
    request.setSpaceUid("S7");
    request.setExpiresInDays(30);

    SystemSpaceResponse detail = service.generateInviteCode(request);

    assertNotNull(detail.getInviteCode());
    // 30 天有效期（允许调用期间的时间误差）
    assertTrue(detail.getInviteExpiresTime().isAfter(LocalDateTime.now().plusDays(29)));
  }

  @Test
  void plainMember_cannotGenerateInviteCode() {
    loginAs(3L, "U3", UserRoleType.USER);
    when(spaceCache.requireSpace("S7")).thenReturn(space(7L, "S7", "空间A"));
    when(userSpaceRepository.getList(any()))
        .thenReturn(List.of(callerMembership(3L, 7L, SpaceRoleType.MEMBER)));

    SystemSpaceInviteCodeRequest request = new SystemSpaceInviteCodeRequest();
    request.setSpaceUid("S7");

    assertThrows(Exception.class, () -> service.generateInviteCode(request));
    verify(spaceRepository, never()).update(any());
  }
}
