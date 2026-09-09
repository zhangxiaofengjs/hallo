package com.hallo.fw.context;

import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.BeanUtils;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

import com.hallo.api.common.HalloConstants;
import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.UserStatus;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.shared.repository.UserRepository;
import com.hallo.api.user.mapper.model.UserModel;
import com.hallo.fw.config.system.AiConfig;
import com.hallo.fw.exception.BizException;
import com.hallo.fw.util.FWLogUtil;

import lombok.RequiredArgsConstructor;

/**
 * 在线用户缓存管理
 * 
 * @author zhangxiaofeng
 * @create 2025年10月11日 14:24:08
 */
@Component
@RequiredArgsConstructor
public class UserCache {
  private static final String CACHE_KEY = "user-cache";

  private final UserRepository userRepository;
  private final AiConfig aiConfig;
  private final CacheManager cacheManager;
  private volatile User HALLO_BOT;

  /**
   * JVM 内存级在线状态缓存，不写入数据库，仅用于实时在线/离线状态管理
   */
  private final ConcurrentHashMap<String, UserStatus> onlineMap = new ConcurrentHashMap<>();

  /**
   * 从缓存中获取用户信息
   * 缓存名称为"userCache"，key为userId
   * 第一次调用时会执行方法体，之后会从缓存中获取
   */
  @Cacheable(value = CACHE_KEY, key = "#uid")
  public User getUser(String uid) {
    // 当缓存中没有时，会执行这个方法从数据库查询
    FWLogUtil.info("从数据库查询用户信息: " + uid);
    UserRepositoryModel user = userRepository.getUserByUid(uid);

    if (user == null) {
      return null;
    }

    if (HalloConstants.SYSTEM_BOT_ACCOUNT.equals(user.getAccount())) {
      return getHalloBotOrNull();
    }

    UserModel dto = new UserModel();
    BeanUtils.copyProperties(user, dto);
    return User.from(dto);
  }

  /**
   * 取得系统机器人
   *
   * @return
   */
  public User getHalloBot() {
    User bot = getHalloBotOrNull();
    if (bot == null) {
      throw new BizException("请初始化聊天机器人");
    }
    return bot;
  }

  /**
   * 取得系统机器人，未初始化时返回 null（不抛异常），供发送路径做轻量预判
   */
  public User getHalloBotOrNull() {
    if (HALLO_BOT != null) {
      return HALLO_BOT;
    }

    UserRepositoryModel habot = userRepository.getUserByAccount(HalloConstants.SYSTEM_BOT_ACCOUNT);
    if (habot == null) {
      return null;
    }
    UserModel dto = new UserModel();
    BeanUtils.copyProperties(habot, dto);

    // 设置机器人状态
    dto.setStatus(aiConfig.isEnabled() ? UserStatus.ONLINE : UserStatus.OFFLINE);
    HALLO_BOT = User.from(dto);

    return HALLO_BOT;
  }

  /**
   * 清除机器人缓存：ai.* 配置（如开关）更新后调用，下次读取按最新配置重建状态。
   * 同时清除 @Cacheable 中机器人条目，避免 getUser 在开关切换后返回陈旧状态
   */
  public void clearHalloBot() {
    HALLO_BOT = null;
    UserRepositoryModel bot = userRepository.getUserByAccount(HalloConstants.SYSTEM_BOT_ACCOUNT);
    if (bot != null) {
      Cache cache = cacheManager.getCache(CACHE_KEY);
      if (cache != null) {
        cache.evict(bot.getUid());
      }
    }
  }

  /**
   * 设置用户在线
   */
  public void setOnline(String uid) {
    onlineMap.put(uid, UserStatus.ONLINE);
  }

  /**
   * 设置用户离线
   */
  public void setOffline(String uid) {
    onlineMap.put(uid, UserStatus.OFFLINE);
  }

  /**
   * 判断用户是否在线：系统机器人跟随 ai.enabled 开关，其余用户查在线缓存
   */
  public boolean isOnline(String uid) {
    return UserStatus.ONLINE.equals(getStatus(uid));
  }

  /**
   * 获取用户在线状态：系统机器人跟随 ai.enabled 开关（启用时常驻在线），
   * 其余用户查在线缓存，不在缓存中返回 OFFLINE
   */
  public UserStatus getStatus(String uid) {
    if (uid != null) {
      User bot = getHalloBotOrNull();
      if (bot != null && uid.equals(bot.getUid())) {
        return bot.getStatus();
      }
    }
    return onlineMap.getOrDefault(uid, UserStatus.OFFLINE);
  }

  /**
   * 清除指定用户的缓存
   */
  @CacheEvict(value = CACHE_KEY, key = "#uid")
  public void clearUserCache(String uid) {
    // 当用户信息更新时调用此方法清除缓存
    FWLogUtil.info("清除用户缓存: " + uid);
  }

  /**
   * 清除所有用户缓存
   */
  @CacheEvict(value = CACHE_KEY, allEntries = true)
  public void clearAllUserCache() {
    FWLogUtil.info("清除所有用户缓存");
  }
}
