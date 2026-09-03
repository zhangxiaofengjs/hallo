package com.hallo.fw.context;

import org.springframework.beans.BeanUtils;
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

import lombok.RequiredArgsConstructor;

/**
 * 在线用户缓存管理
 * 
 * @author zhangxiaofeng
 * @create 2025年10月11日 14:24:08
 */
@Component
@RequiredArgsConstructor
public class OnlineUserContext {
  private static final String CACHE_KEY = "login-user-cache";

  private final UserRepository userRepository;
  private final AiConfig aiConfig;
  private volatile User HALLO_BOT;

  /**
   * 从缓存中获取用户信息
   * 缓存名称为"userCache"，key为userId
   * 第一次调用时会执行方法体，之后会从缓存中获取
   */
  @Cacheable(value = CACHE_KEY, key = "#uid")
  public User getUser(String uid) {
    // 当缓存中没有时，会执行这个方法从数据库查询
    System.out.println("从数据库查询用户信息: " + uid);
    UserRepositoryModel user = userRepository.getUserByUid(uid);

    if (user == null) {
      return null;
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
   * 清除机器人缓存：ai.* 配置（如开关）更新后调用，下次读取按最新配置重建状态
   */
  public void clearHalloBot() {
    HALLO_BOT = null;
  }

  /**
   * 清除指定用户的缓存
   */
  @CacheEvict(value = CACHE_KEY, key = "#uid")
  public void clearUserCache(String uid) {
    // 当用户信息更新时调用此方法清除缓存
    System.out.println("清除用户缓存: " + uid);
  }

  /**
   * 清除所有用户缓存
   */
  @CacheEvict(value = CACHE_KEY, allEntries = true)
  public void clearAllUserCache() {
    System.out.println("清除所有用户缓存");
  }
}
