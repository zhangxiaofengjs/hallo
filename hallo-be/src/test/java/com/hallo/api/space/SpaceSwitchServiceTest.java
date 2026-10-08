package com.hallo.api.space;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.hallo.api.common.enums.SpaceRoleType;
import com.hallo.api.common.dto.User;
import com.hallo.api.shared.mapper.SpaceRepositoryMapper;
import com.hallo.api.shared.mapper.UserSpaceRepositoryMapper;
import com.hallo.api.shared.mapper.model.SpaceRepositoryModel;
import com.hallo.api.shared.mapper.model.UserSpaceRepositoryModel;
import com.hallo.api.shared.mapper.parameter.SpaceRepositoryParam;
import com.hallo.api.shared.mapper.parameter.UserSpaceRepositoryParam;
import com.hallo.api.shared.repository.SpaceRepository;
import com.hallo.api.shared.repository.UserSpaceRepository;
import com.hallo.api.space.mapper.SpaceMembershipMapper;
import com.hallo.api.space.mapper.model.SpaceMembershipModel;
import com.hallo.api.space.mapper.parameter.SpaceMembershipParam;
import com.hallo.api.components.space.SpaceCache;
import com.hallo.api.space.service.SpaceService;
import com.hallo.api.shared.repository.SystemConfigRepository;
import com.hallo.fw.context.UserCache;

class SpaceSwitchServiceTest {
  private final List<Long> memberSpaceIds = new ArrayList<>();
  private final List<SpaceRepositoryModel> insertedSpaces = new ArrayList<>();
  private final List<UserSpaceRepositoryModel> insertedMemberships = new ArrayList<>();

  private UserCache userCache;
  private SpaceService spaceService;

  @BeforeEach
  void setUp() {
    memberSpaceIds.clear();
    memberSpaceIds.add(10L);
    insertedSpaces.clear();
    insertedMemberships.clear();

    userCache = mock(UserCache.class);
    when(userCache.getUser("U1")).thenReturn(new User().setId(1L).setUid("U1"));

    SpaceRepositoryMapper fakeSpaceMapper = new SpaceRepositoryMapper() {
      @Override
      public List<SpaceRepositoryModel> getList(SpaceRepositoryParam param) {
        if (param.getUid() != null && "S1".equals(param.getUid())) {
          SpaceRepositoryModel space = new SpaceRepositoryModel();
          space.setId(10L);
          space.setUid(param.getUid());
          space.setName("测试空间");
          return List.of(space);
        }
        if (param.getUid() != null && "S2".equals(param.getUid())) {
          SpaceRepositoryModel space = new SpaceRepositoryModel();
          space.setId(20L);
          space.setUid(param.getUid());
          space.setName("其他空间");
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
        Long spaceId = param.getSpaceId();
        if (spaceId != null && memberSpaceIds.contains(spaceId)) {
          UserSpaceRepositoryModel m = new UserSpaceRepositoryModel();
          m.setUserId(param.getUserId());
          m.setSpaceId(spaceId);
          return List.of(m);
        }
        return new ArrayList<>();
      }

      @Override
      public void insert(UserSpaceRepositoryModel membership) {
        insertedMemberships.add(membership);
      }

      @Override
      public void update(UserSpaceRepositoryModel membership) {
      }

      @Override
      public void delete(Long userId, Long spaceId) {
      }
    };

    SpaceMembershipMapper fakeMembershipMapper = new SpaceMembershipMapper() {
      @Override
      public List<SpaceMembershipModel> getList(SpaceMembershipParam param) {
        if (param.getUserId() != null) {
          List<SpaceMembershipModel> result = new ArrayList<>();
          for (Long spaceId : memberSpaceIds) {
            SpaceMembershipModel membership = new SpaceMembershipModel();
            membership.setUserId(param.getUserId());
            membership.setSpaceId(spaceId);
            membership.setSpaceUid(spaceId == 10L ? "S1" : "S" + spaceId);
            membership.setName(spaceId == 10L ? "测试空间" : "空间" + spaceId);
            membership.setRole(SpaceRoleType.OWNER);
            result.add(membership);
          }
          return result;
        }
        return new ArrayList<>();
      }
    };

    UserSpaceRepository userSpaceRepository = new UserSpaceRepository(fakeUserSpaceMapper);
    SpaceRepository spaceRepository = new SpaceRepository(fakeSpaceMapper);
    spaceService = new SpaceService(spaceRepository, userSpaceRepository, fakeMembershipMapper, userCache,
        mock(SystemConfigRepository.class), mock(SpaceCache.class));
  }

  @Test
  void createSpace_insertsSpaceAndMembershipWithAuditValues() {
    spaceService.createSpace("U1", "默认空间", SpaceRoleType.OWNER);
    assertEquals(1, insertedSpaces.size());
    SpaceRepositoryModel space = insertedSpaces.get(0);
    assertNotNull(space.getUid());
    assertEquals("默认空间", space.getName());
    assertEquals(1, space.getCreatedUserId());
    assertEquals(1, space.getUpdatedUserId());
    assertEquals(1, insertedMemberships.size());
    UserSpaceRepositoryModel membership = insertedMemberships.get(0);
    assertEquals(1, membership.getUserId());
    assertEquals(100, membership.getSpaceId());
    assertEquals(SpaceRoleType.OWNER, membership.getRole());
    assertEquals(1, membership.getCreatedUserId());
    assertEquals(1, membership.getUpdatedUserId());
  }
}
