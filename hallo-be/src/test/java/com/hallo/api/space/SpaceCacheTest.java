package com.hallo.api.space;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;

import com.hallo.api.common.dto.User;
import com.hallo.api.components.space.SpaceCache;
import com.hallo.api.shared.mapper.SpaceRepositoryMapper;
import com.hallo.api.shared.mapper.UserSpaceRepositoryMapper;
import com.hallo.api.shared.mapper.model.SpaceRepositoryModel;
import com.hallo.api.shared.mapper.model.UserSpaceRepositoryModel;
import com.hallo.api.shared.mapper.parameter.SpaceRepositoryParam;
import com.hallo.api.shared.mapper.parameter.UserSpaceRepositoryParam;
import com.hallo.api.shared.repository.SpaceRepository;
import com.hallo.api.shared.repository.UserSpaceRepository;
import com.hallo.fw.context.UserCache;
import com.hallo.fw.exception.BizException;

/**
 * 走真实 Spring 容器与缓存代理：{@code @Cacheable} / {@code @CacheEvict} 只有经过代理才生效，
 * 直接 new 出对象测不到缓存行为。
 *
 * <p>
 * 重点盯两件事：命中后不再回源 DB；不存在的空间不会被缓存住（否则一次误请求就把它永久拉黑）。
 */
class SpaceCacheTest {
  private final AtomicInteger spaceQueries = new AtomicInteger();
  private final AtomicInteger memberQueries = new AtomicInteger();
  private final Map<String, Long> spacesByUid = new LinkedHashMap<>();
  private final Set<String> memberships = new HashSet<>();

  private AnnotationConfigApplicationContext context;
  private SpaceCache cache;

  /**
   * 与生产一致：{@code spring.cache.type: simple} 由 Boot 装配出 ConcurrentMapCacheManager，
   * 裸容器里没有，得自己补一个，否则 @EnableCaching 找不到 CacheManager。
   */
  @Configuration
  @EnableCaching
  static class CachingConfig {
  }

  @BeforeEach
  void setUp() {
    spacesByUid.clear();
    memberships.clear();
    spaceQueries.set(0);
    memberQueries.set(0);
    spacesByUid.put("S1", 10L);
    spacesByUid.put("S2", 20L);
    memberships.add("1#10");
    memberships.add("2#10");
    memberships.add("3#20");

    UserCache userCache = mock(UserCache.class);
    when(userCache.getUser("U1")).thenReturn(new User().setId(1L).setUid("U1"));
    when(userCache.getUser("U2")).thenReturn(new User().setId(2L).setUid("U2"));
    when(userCache.getUser("U3")).thenReturn(new User().setId(3L).setUid("U3"));
    when(userCache.getUser("U404")).thenReturn(null);

    SpaceRepository spaceRepository = new SpaceRepository(fakeSpaceMapper());
    UserSpaceRepository userSpaceRepository = new UserSpaceRepository(fakeUserSpaceMapper());
    ConcurrentMapCacheManager cacheManager = new ConcurrentMapCacheManager("space-cache", "space-membership-cache");

    context = new AnnotationConfigApplicationContext();
    context.registerBean(CacheManager.class, () -> cacheManager);
    context.registerBean(SpaceCache.class,
        () -> new SpaceCache(userCache, spaceRepository, userSpaceRepository, cacheManager));
    context.register(CachingConfig.class);
    context.refresh();
    cache = context.getBean(SpaceCache.class);
  }

  @AfterEach
  void tearDown() {
    context.close();
  }

  private SpaceRepositoryMapper fakeSpaceMapper() {
    return new SpaceRepositoryMapper() {
      @Override
      public List<SpaceRepositoryModel> getList(SpaceRepositoryParam param) {
        spaceQueries.incrementAndGet();
        String uid = param.getUid();
        if (uid == null && param.getId() != null) {
          uid = spacesByUid.entrySet().stream()
              .filter(e -> e.getValue().equals(param.getId()))
              .map(Map.Entry::getKey)
              .findFirst().orElse(null);
        }
        Long id = uid == null ? null : spacesByUid.get(uid);
        if (id == null) {
          return new ArrayList<>();
        }
        SpaceRepositoryModel space = new SpaceRepositoryModel();
        space.setId(id);
        space.setUid(uid);
        return List.of(space);
      }

      @Override
      public int insert(SpaceRepositoryModel space) {
        throw new UnsupportedOperationException();
      }

      @Override
      public int update(SpaceRepositoryModel space) {
        throw new UnsupportedOperationException();
      }
    };
  }

  private UserSpaceRepositoryMapper fakeUserSpaceMapper() {
    return new UserSpaceRepositoryMapper() {
      @Override
      public List<UserSpaceRepositoryModel> getList(UserSpaceRepositoryParam param) {
        memberQueries.incrementAndGet();
        if (param.getUserId() == null || param.getSpaceId() == null
            || !memberships.contains(param.getUserId() + "#" + param.getSpaceId())) {
          return new ArrayList<>();
        }
        UserSpaceRepositoryModel membership = new UserSpaceRepositoryModel();
        membership.setUserId(param.getUserId());
        membership.setSpaceId(param.getSpaceId());
        return List.of(membership);
      }

      @Override
      public void insert(UserSpaceRepositoryModel membership) {
        throw new UnsupportedOperationException();
      }

      @Override
      public void update(UserSpaceRepositoryModel membership) {
        throw new UnsupportedOperationException();
      }

      @Override
      public void delete(Long userId, Long spaceId) {
        throw new UnsupportedOperationException();
      }
    };
  }

  @Test
  void requireSpace_returnsModelForKnownSpace() {
    assertEquals(10L, cache.requireSpace("S1").getId());
    assertEquals(20L, cache.requireSpace("S2").getId());
  }

  @Test
  void requireSpace_queriesOnceForRepeatedCalls() {
    assertEquals(10L, cache.requireSpace("S1").getId());
    assertEquals(10L, cache.requireSpace("S1").getId());
    assertEquals(1, spaceQueries.get());
  }

  @Test
  void requireSpace_throwsForUnknownSpace() {
    assertThrows(BizException.class, () -> cache.requireSpace("S404"));
  }

  /**
   * 异常路径不落缓存：先探测一个尚不存在的空间，随后它被创建出来，必须能正常取到主键。
   * 若负结果被缓存，这里会一直抛，空间将永久不可用。
   */
  @Test
  void requireSpace_doesNotCacheNegativeResult() {
    assertThrows(BizException.class, () -> cache.requireSpace("S404"));
    spacesByUid.put("S404", 40L);
    assertEquals(40L, cache.requireSpace("S404").getId());
    assertEquals(2, spaceQueries.get());
  }

  @Test
  void hasMembership_returnsTrueForKnownMember() {
    assertTrue(cache.hasMembership("U1", "S1"));
  }

  @Test
  void hasMembership_returnsFalseForNonMember() {
    assertFalse(cache.hasMembership("U3", "S1"));
  }

  @Test
  void hasMembership_returnsFalseForUnknownSpace() {
    assertFalse(cache.hasMembership("U1", "S404"));
  }

  @Test
  void hasMembership_returnsFalseForUnknownUser() {
    assertFalse(cache.hasMembership("U404", "S1"));
  }

  @Test
  void hasMembership_queriesOnceForRepeatedCalls() {
    assertTrue(cache.hasMembership("U1", "S1"));
    assertTrue(cache.hasMembership("U1", "S1"));
    assertEquals(1, memberQueries.get());
  }

  @Test
  void evictMembership_forcesRequery() {
    assertTrue(cache.hasMembership("U1", "S1"));
    cache.evictMembership("U1", "S1");
    assertTrue(cache.hasMembership("U1", "S1"));
    assertEquals(2, memberQueries.get());
  }

  /**
   * 精确淘汰只影响这一对组合：同空间其他成员的关系没变，不该被清掉重查。
   * 改造前这里会连带扫描清掉整空间/整用户的条目。
   */
  @Test
  void evictMembership_leavesOtherPairsCached() {
    assertTrue(cache.hasMembership("U1", "S1"));
    assertTrue(cache.hasMembership("U2", "S1"));
    assertTrue(cache.hasMembership("U2", 10L));
    assertEquals(3, memberQueries.get());

    cache.evictMembership("U1", "S1");
    assertTrue(cache.hasMembership("U1", "S1"));
    assertEquals(4, memberQueries.get());

    assertTrue(cache.hasMembership("U2", "S1"));
    assertTrue(cache.hasMembership("U2", 10L));
    assertEquals(4, memberQueries.get(), "U2 的两个键均未淘汰，不应回源");
  }

  /**
   * 按 spaceUid 淘汰时，同一成员的 spaceId 键一并失效，调用方无需再调 Long 重载。
   */
  @Test
  void evictMembership_bySpaceUid_alsoEvictsSpaceIdKey() {
    assertTrue(cache.hasMembership("U1", "S1"));
    assertTrue(cache.hasMembership("U1", 10L));
    assertEquals(2, memberQueries.get());

    cache.evictMembership("U1", "S1");

    assertTrue(cache.hasMembership("U1", "S1"));
    assertTrue(cache.hasMembership("U1", 10L));
    assertEquals(4, memberQueries.get());
  }

  /**
   * 按 spaceId 淘汰时，同一成员的 spaceUid 键一并失效。
   */
  @Test
  void evictMembership_bySpaceId_alsoEvictsSpaceUidKey() {
    assertTrue(cache.hasMembership("U1", "S1"));
    assertTrue(cache.hasMembership("U1", 10L));
    assertEquals(2, memberQueries.get());

    cache.evictMembership("U1", 10L);

    assertTrue(cache.hasMembership("U1", "S1"));
    assertTrue(cache.hasMembership("U1", 10L));
    assertEquals(4, memberQueries.get());
  }
}
