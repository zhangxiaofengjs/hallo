package com.hallo.api.components.cache;

import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

import com.hallo.api.common.enums.UserStatus;

/**
 * JVM 内存级在线状态缓存
 * 不写入数据库，仅用于实时在线/离线状态管理
 *
 * @author caochi
 */
@Component
public class OnlineStatusCache {

  private final ConcurrentHashMap<String, UserStatus> onlineMap = new ConcurrentHashMap<>();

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
   * 判断用户是否在线
   */
  public boolean isOnline(String uid) {
    return UserStatus.ONLINE.equals(onlineMap.get(uid));
  }

  /**
   * 获取用户在线状态，不在缓存中则返回 OFFLINE
   */
  public UserStatus getStatus(String uid) {
    return onlineMap.getOrDefault(uid, UserStatus.OFFLINE);
  }

  /**
   * 移除用户（用于清理）
   */
  public void remove(String uid) {
    onlineMap.remove(uid);
  }

  /**
   * 获取在线人数
   */
  public int getOnlineCount() {
    return (int) onlineMap.values().stream()
        .filter(s -> s == UserStatus.ONLINE)
        .count();
  }
}
