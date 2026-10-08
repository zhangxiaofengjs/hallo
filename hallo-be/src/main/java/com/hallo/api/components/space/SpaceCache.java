package com.hallo.api.components.space;

import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

import com.hallo.api.common.dto.User;
import com.hallo.api.shared.mapper.model.SpaceRepositoryModel;
import com.hallo.api.shared.repository.SpaceRepository;
import com.hallo.api.shared.repository.UserSpaceRepository;
import com.hallo.fw.context.UserCache;
import com.hallo.fw.exception.BizException;

import lombok.RequiredArgsConstructor;

/**
 * 请求入口的空间身份（{@code spaceUid→spaceId}）与成员关系（{@code userUid#spaceUid} /
 * {@code userUid#spaceId} 双键 → boolean）缓存。
 * 空间映射恒定不淘汰；成员关系变更时由 {@link #evictMembership} 按条目精确淘汰。JVM 本地缓存。
 */
@Component
@RequiredArgsConstructor
public class SpaceCache {
  private static final String SPACE_CACHE = "space-cache";
  private static final String MEMBERSHIP_CACHE = "space-membership-cache";

  private final UserCache userCache;
  private final SpaceRepository spaceRepository;
  private final UserSpaceRepository userSpaceRepository;
  private final CacheManager cacheManager;

  /**
   * 取空间全量信息，空间不存在抛 {@link BizException}。调用方从返回的 model 上取
   * 主键、锁定态等，不再为单个字段各建缓存。
   *
   * <p>
   * 刻意抛异常而不是返回 null：{@code @Cacheable} 仅在方法正常返回时写入，异常路径不落缓存，
   * 因此不存在的 spaceUid 不会被缓存住。调用方（{@code JwtInterceptor}）本就靠捕获异常回 400，
   * 语义不变，而随机 spaceUid 探测撑不大这个缓存。
   */
  @Cacheable(value = SPACE_CACHE, key = "#spaceUid")
  public SpaceRepositoryModel requireSpace(String spaceUid) {
    SpaceRepositoryModel space = spaceRepository.getSpace(spaceUid);
    if (space == null || space.getId() == null) {
      BizException.throwException("空间不存在:{}", spaceUid);
    }
    return space;
  }

  /**
   * 淘汰空间信息缓存（后台更新空间基本信息/锁定态后调用）。
   */
  public void evictSpace(String spaceUid) {
    Cache cache = cacheManager.getCache(SPACE_CACHE);
    if (cache != null) {
      cache.evict(spaceUid);
    }
  }

  /**
   * 是否为空间成员，结果（含 false）一并缓存。
   *
   * <p>
   * 这里直连 {@link SpaceRepository} 取 spaceId，不能改调 {@link #requireSpace}：
   * 同类自调用不经过代理，注解不生效，空间身份就会每次回源 DB，白缓存。
   */
  @Cacheable(value = MEMBERSHIP_CACHE, key = "#userUid + '#' + #spaceUid")
  public boolean hasMembership(String userUid, String spaceUid) {
    User user = userCache.getUser(userUid);
    if (user == null || user.getId() == null) {
      return false;
    }
    SpaceRepositoryModel space = spaceRepository.getSpace(spaceUid);
    if (space == null || space.getId() == null) {
      return false;
    }
    return userSpaceRepository.hasMember(user.getId(), space.getId());
  }

  /**
   * 是否为空间成员（按空间主键，供无 spaceUid 上下文的场景，如文件下载）。
   *
   * <p>
   * 缓存键用 {@code userUid#spaceId}，与 {@link #hasMembership} 的
   * {@code userUid#spaceUid} 不冲突
   * （spaceUid 是 UUID，不会是纯数字主键）。成员变更时调用任一 {@link #evictMembership} 重载，
   * 两个键会一并淘汰。
   */
  @Cacheable(value = MEMBERSHIP_CACHE, key = "#userUid + '#' + #spaceId")
  public boolean hasMembership(String userUid, Long spaceId) {
    User user = userCache.getUser(userUid);
    if (user == null || user.getId() == null) {
      return false;
    }
    return userSpaceRepository.hasMember(user.getId(), spaceId);
  }

  /**
   * 淘汰该成员的成员关系缓存：{@code userUid#spaceUid} 与 {@code userUid#spaceId} 两个键一并清除，
   * 调用方无需再调 {@link #evictMembership(String, Long)}。
   *
   * <p>
   * 两个键指向同一成员事实，成员变更时都必须失效。这里解析出 spaceId 后程序化清键，
   * 不用 {@code @CacheEvict} 互调：同类自调用不经过代理，注解不生效。空间已删除时只清已知键。
   */
  public void evictMembership(String userUid, String spaceUid) {
    SpaceRepositoryModel space = spaceRepository.getSpace(spaceUid);
    Long spaceId = space == null ? null : space.getId();
    evictMembershipKeys(userUid, spaceUid, spaceId);
  }

  /**
   * 淘汰该成员的成员关系缓存：{@code userUid#spaceId} 与 {@code userUid#spaceUid} 两个键一并清除。
   * 与 {@link #evictMembership(String, String)} 等价，供只有 spaceId 上下文的场景使用。
   */
  public void evictMembership(String userUid, Long spaceId) {
    SpaceRepositoryModel space = spaceRepository.getSpace(spaceId);
    String spaceUid = space == null ? null : space.getUid();
    evictMembershipKeys(userUid, spaceUid, spaceId);
  }

  private void evictMembershipKeys(String userUid, String spaceUid, Long spaceId) {
    Cache cache = cacheManager.getCache(MEMBERSHIP_CACHE);
    if (spaceUid != null) {
      cache.evict(userUid + "#" + spaceUid);
    }
    if (spaceId != null) {
      cache.evict(userUid + "#" + spaceId);
    }
  }
}
