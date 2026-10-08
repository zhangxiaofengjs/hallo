package com.hallo.api.space;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.SpaceRoleType;
import com.hallo.api.common.enums.UserRoleType;
import com.hallo.api.components.space.SpaceCache;
import com.hallo.api.shared.mapper.SpaceRepositoryMapper;
import com.hallo.api.shared.mapper.UserSpaceRepositoryMapper;
import com.hallo.api.shared.mapper.model.SpaceRepositoryModel;
import com.hallo.api.shared.mapper.model.UserSpaceRepositoryModel;
import com.hallo.api.shared.mapper.parameter.SpaceRepositoryParam;
import com.hallo.api.shared.mapper.parameter.UserSpaceRepositoryParam;
import com.hallo.api.shared.repository.SpaceRepository;
import com.hallo.api.shared.repository.SystemConfigRepository;
import com.hallo.api.shared.repository.UserSpaceRepository;
import com.hallo.api.space.dto.SpaceDto;
import com.hallo.api.space.dto.SpaceMemberDto;
import com.hallo.api.space.mapper.SpaceMembershipMapper;
import com.hallo.api.space.mapper.model.SpaceMembershipModel;
import com.hallo.api.space.mapper.parameter.SpaceMembershipParam;
import com.hallo.api.space.service.SpaceService;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.context.SpaceScope;
import com.hallo.fw.context.UserCache;
import com.hallo.fw.exception.BizException;

class SpaceServiceTest {
  private static final Long SPACE_ID = 10L;
  private static final String SPACE_UID = "S1";

  private final List<SpaceMembershipModel> members = new ArrayList<>();
  private final List<SpaceRepositoryModel> insertedSpaces = new ArrayList<>();
  private final List<UserSpaceRepositoryModel> insertedMemberships = new ArrayList<>();
  private final List<String> roleUpdates = new ArrayList<>();
  private final List<String> memberDeletes = new ArrayList<>();
  private int ownedCount = 0;

  private UserCache userCache;
  private SystemConfigRepository systemConfigRepository;
  private SpaceCache spaceCache;
  private SpaceService spaceService;

  @BeforeEach
  void setUp() {
    members.clear();
    members.add(member(1, "U1", SpaceRoleType.OWNER));
    members.add(member(2, "U2", SpaceRoleType.MEMBER));
    insertedSpaces.clear();
    insertedMemberships.clear();
    roleUpdates.clear();
    memberDeletes.clear();
    ownedCount = 0;

    userCache = mock(UserCache.class);
    when(userCache.getUser("U1")).thenReturn(new User().setId(1L).setUid("U1"));
    when(userCache.getUser("U2")).thenReturn(new User().setId(2L).setUid("U2"));

    systemConfigRepository = mock(SystemConfigRepository.class);
    when(systemConfigRepository.getValue("space.max-user-created", 1)).thenReturn(1);

    spaceCache = mock(SpaceCache.class);

    SpaceRepositoryMapper fakeSpaceMapper = new SpaceRepositoryMapper() {
      @Override
      public List<SpaceRepositoryModel> getList(SpaceRepositoryParam param) {
        if (param.getUid() != null && SPACE_UID.equals(param.getUid())) {
          SpaceRepositoryModel space = new SpaceRepositoryModel();
          space.setId(SPACE_ID);
          space.setUid(param.getUid());
          space.setName("测试空间");
          return List.of(space);
        }
        return new ArrayList<>();
      }

      @Override
      public int insert(SpaceRepositoryModel space) {
        insertedSpaces.add(space);
        space.setId(100L);
        return 1;
      }
    };

    UserSpaceRepositoryMapper fakeUserSpaceMapper = new UserSpaceRepositoryMapper() {
      @Override
      public List<UserSpaceRepositoryModel> getList(UserSpaceRepositoryParam param) {
        if (SPACE_ID.equals(param.getSpaceId())) {
          UserSpaceRepositoryModel m = new UserSpaceRepositoryModel();
          m.setUserId(param.getUserId());
          m.setSpaceId(param.getSpaceId());
          return List.of(m);
        }
        if (param.getUserId() != null && param.getSpaceId() == null) {
          List<UserSpaceRepositoryModel> result = new ArrayList<>();
          for (int i = 0; i < ownedCount; i++) {
            UserSpaceRepositoryModel m = new UserSpaceRepositoryModel();
            m.setUserId(param.getUserId());
            m.setSpaceId(SPACE_ID + i);
            m.setRole(SpaceRoleType.OWNER);
            result.add(m);
          }
          return result;
        }
        return new ArrayList<>();
      }

      @Override
      public void insert(UserSpaceRepositoryModel membership) {
        insertedMemberships.add(membership);
      }

      @Override
      public void update(UserSpaceRepositoryModel membership) {
        roleUpdates.add(membership.getUserId() + "|" + membership.getSpaceId() + "|" + membership.getRole());
        for (SpaceMembershipModel m : members) {
          if (m.getUserId() != null && m.getUserId().equals(membership.getUserId())) {
            m.setRole(membership.getRole());
          }
        }
      }

      @Override
      public void delete(Long userId, Long spaceId) {
        memberDeletes.add(userId + "|" + spaceId);
        members.removeIf(m -> m.getUserId().equals(userId));
      }
    };

    SpaceMembershipMapper fakeMembershipMapper = new SpaceMembershipMapper() {
      @Override
      public List<SpaceMembershipModel> getList(SpaceMembershipParam param) {
        if (param.getUserId() != null) {
          List<SpaceMembershipModel> result = new ArrayList<>();
          for (int i = 0; i < ownedCount; i++) {
            SpaceMembershipModel membership = new SpaceMembershipModel();
            membership.setUserId(param.getUserId());
            membership.setSpaceId(SPACE_ID + i);
            membership.setSpaceUid(SPACE_UID + i);
            membership.setName("测试空间" + i);
            membership.setRole(SpaceRoleType.OWNER);
            result.add(membership);
          }
          return result;
        }
        if (param.getSpaceId() != null) {
          return new ArrayList<>(members);
        }
        return new ArrayList<>();
      }
    };

    UserSpaceRepository userSpaceRepository = new UserSpaceRepository(fakeUserSpaceMapper);
    SpaceRepository spaceRepository = new SpaceRepository(fakeSpaceMapper);
    spaceService = new SpaceService(spaceRepository, userSpaceRepository, fakeMembershipMapper, userCache,
        systemConfigRepository, spaceCache);
  }

  @AfterEach
  void tearDown() {
    SpaceContext.clear();
    RequestContextHolder.resetRequestAttributes();
  }

  private static SpaceMembershipModel member(long userId, String userUid, SpaceRoleType role) {
    SpaceMembershipModel m = new SpaceMembershipModel();
    m.setUserId(userId);
    m.setUserUid(userUid);
    m.setNickname("用户" + userId);
    m.setRole(role);
    return m;
  }

  private void loginAs(int userId, String userUid, UserRoleType role) {
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.setAttribute(SecurityContext.REQUEST_KEY_LOGIN_USER,
        new User().setId((long) userId).setUid(userUid).setRole(role));
    RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    SpaceContext.set(new SpaceScope(SPACE_ID, SPACE_UID));
  }

  @Test
  void createUserSpace_rejectsWhenOwnedCountReachesLimit() {
    ownedCount = 1;
    assertThrows(BizException.class, () -> spaceService.createUserSpace("U1", "新空间", "描述"));
    assertTrue(insertedSpaces.isEmpty());
    assertTrue(insertedMemberships.isEmpty());
  }

  @Test
  void createUserSpace_succeedsUnderLimit() {
    ownedCount = 0;
    SpaceDto res = spaceService.createUserSpace("U1", "新空间", "描述");
    assertEquals(1, insertedSpaces.size());
    SpaceRepositoryModel space = insertedSpaces.get(0);
    assertNotNull(space.getUid());
    assertEquals("新空间", space.getName());
    assertEquals("描述", space.getDescription());
    assertEquals(1L, space.getCreatedUserId());
    assertEquals(1L, space.getUpdatedUserId());
    assertEquals(1, insertedMemberships.size());
    UserSpaceRepositoryModel membership = insertedMemberships.get(0);
    assertEquals(1L, membership.getUserId());
    assertEquals(100L, membership.getSpaceId());
    assertEquals(SpaceRoleType.OWNER, membership.getRole());
    assertEquals(space.getUid(), res.getSpaceUid());
    assertEquals(SpaceRoleType.OWNER, res.getRole());
  }

  @Test
  void createUserSpace_rejectsBlankName() {
    assertThrows(BizException.class, () -> spaceService.createUserSpace("U1", "  ", null));
    assertTrue(insertedSpaces.isEmpty());
  }

  @Test
  void listMembers_returnsMembersWithRole() {
    loginAs(1, "U1", UserRoleType.USER);
    List<SpaceMemberDto> res = spaceService.listMembers();
    assertEquals(2, res.size());
    assertEquals(1L, res.get(0).getUserId());
    assertEquals("U1", res.get(0).getUserUid());
    assertEquals("用户1", res.get(0).getNickname());
    assertEquals(SpaceRoleType.OWNER, res.get(0).getRole());
  }

  @Test
  void updateMemberRole_rejectsDemotingLastOwner() {
    loginAs(1, "U1", UserRoleType.USER);
    assertThrows(BizException.class,
        () -> spaceService.updateMemberRole(1L, SpaceRoleType.MEMBER));
    assertTrue(roleUpdates.isEmpty());
  }

  @Test
  void updateMemberRole_allowsDemotingOwnerWhenAnotherOwnerExists() {
    members.add(member(3, "U3", SpaceRoleType.OWNER));
    loginAs(1, "U1", UserRoleType.USER);
    spaceService.updateMemberRole(3L, SpaceRoleType.ADMIN);
    assertEquals("3|10|ADMIN", roleUpdates.get(0));
    verify(spaceCache).evictMembership("U3", SPACE_UID);
  }

  @Test
  void updateMemberRole_rejectsNonOwnerNonAdmin() {
    loginAs(2, "U2", UserRoleType.USER);
    assertThrows(BizException.class,
        () -> spaceService.updateMemberRole(2L, SpaceRoleType.ADMIN));
    assertTrue(roleUpdates.isEmpty());
  }

  @Test
  void updateMemberRole_allowsGlobalAdmin() {
    loginAs(2, "U2", UserRoleType.ADMIN);
    spaceService.updateMemberRole(2L, SpaceRoleType.ADMIN);
    assertEquals("2|10|ADMIN", roleUpdates.get(0));
    verify(spaceCache).evictMembership("U2", SPACE_UID);
  }

  @Test
  void removeMember_rejectsRemovingLastOwner() {
    loginAs(1, "U1", UserRoleType.USER);
    assertThrows(BizException.class, () -> spaceService.removeMember(1L));
    assertTrue(memberDeletes.isEmpty());
  }

  @Test
  void removeMember_allowsRemovingNonOwner() {
    loginAs(1, "U1", UserRoleType.USER);
    spaceService.removeMember(2L);
    assertEquals("2|10", memberDeletes.get(0));
    verify(spaceCache).evictMembership("U2", SPACE_UID);
  }

  @Test
  void removeMember_rejectsNonMember() {
    loginAs(1, "U1", UserRoleType.USER);
    assertThrows(BizException.class, () -> spaceService.removeMember(99L));
    assertTrue(memberDeletes.isEmpty());
  }
}
