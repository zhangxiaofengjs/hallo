package com.hallo.api.system.space;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.SpaceRoleType;
import com.hallo.api.common.enums.SystemConfigKey;
import com.hallo.api.common.enums.UserRoleType;
import com.hallo.api.components.space.SpaceCache;
import com.hallo.api.shared.mapper.model.SpaceRepositoryModel;
import com.hallo.api.shared.mapper.model.UserSpaceRepositoryModel;
import com.hallo.api.shared.repository.SpaceRepository;
import com.hallo.api.shared.repository.SystemConfigRepository;
import com.hallo.api.shared.repository.UserRepository;
import com.hallo.api.shared.repository.UserSpaceRepository;
import com.hallo.api.system.space.dto.request.SystemSpaceCreateRequest;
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
    // 生产环境 getValue 缺失时返回默认值；mock 需显式给出，避免拆箱 NPE
    when(systemConfigRepository.getValue(SystemConfigKey.SPACE_QUOTA_WARN_PERCENT.getKey(), 90))
        .thenReturn(90);
    when(systemConfigRepository.getValue(SystemConfigKey.SPACE_DEFAULT_QUOTA_BYTES.getKey(),
        10L * 1024 * 1024 * 1024)).thenReturn(10L * 1024 * 1024 * 1024);
    service = new SystemSpaceService(spaceRepository, userSpaceRepository, userRepository,
        spaceCache, systemSpaceMapper, systemConfigRepository);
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
  void transferOwner_targetAlreadyOwner_throws() {
    loginAs(1L, "ADMIN", UserRoleType.ADMIN);
    when(spaceCache.requireSpace("S7")).thenReturn(space(7L, "S7", "空间A"));
    when(systemSpaceMapper.getMembers(any(SystemSpaceMemberParam.class)))
        .thenReturn(List.of(member(9L, "U9", SpaceRoleType.OWNER), member(10L, "U10", SpaceRoleType.OWNER)));
    SystemSpaceTransferRequest request = new SystemSpaceTransferRequest();
    request.setSpaceUid("S7");
    request.setFromUserUid("U9");
    request.setToUserUid("U10");

    assertThrows(Exception.class, () -> service.transferOwner(request));
  }
}
