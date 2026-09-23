package com.hallo.api.chat.presence;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.hallo.api.common.enums.UserStatus;
import com.hallo.api.common.enums.UserEventType;
import com.hallo.api.components.ws.WsMessageSender;
import com.hallo.api.shared.mapper.model.UserGroupRepositoryModel;
import com.hallo.api.shared.mapper.parameter.UserGroupRepositoryParam;
import com.hallo.api.shared.repository.UserFriendRepository;
import com.hallo.api.shared.repository.UserGroupRepository;
import com.hallo.api.shared.repository.UserRepository;
import com.hallo.fw.config.websocket.UserStatusChangedEvent;
import com.hallo.fw.context.UserCache;
import com.hallo.fw.util.FWLogUtil;

import lombok.RequiredArgsConstructor;

/**
 * 在线状态在 chat 侧的落点：订阅 fw 判定好的 {@link UserStatusChangedEvent}，更新本地状态
 * 缓存并广播给好友和群成员。
 * <p>
 * 这一层就是 fw 与 chat 的边界：fw 只把「谁、变成什么状态」递过来，至于在线状态存在哪里、
 * 要通知哪些人，全在 chat 侧。反过来，fw 也就完全不认识这些。
 * <p>
 * 状态跃迁的幂等判定在这里做，是第二道防线——fw 侧的事件已经只在「首个会话建立」
 * 「最后一个会话结束」时发布一次，但调用方仍可能因重连竞态等原因送来重复信号，
 * 而状态广播不该让对端反复闪一次在线。
 *
 * @author zhangxiaofeng
 */
@Component
@RequiredArgsConstructor
public class UserStatusListener {

  private final WsMessageSender wsMessageSender;
  private final UserCache userCache;

  private final UserFriendRepository userFriendRepository;
  private final UserGroupRepository userGroupRepository;
  private final UserRepository userRepository;

  @EventListener
  public void onStatusChanged(UserStatusChangedEvent event) {
    String userUid = event.userUid();

    // 按 UserCache 中的状态跃迁判定：已处于目标状态时不重复广播
    if (event.status() == userCache.getStatus(userUid)) {
      return;
    }

    if (UserStatus.ONLINE == event.status()) {
      userCache.setOnline(userUid);
      broadcastStatusChange(userUid, UserEventType.USER_ONLINE);
    } else {
      userCache.setOffline(userUid);
      broadcastStatusChange(userUid, UserEventType.USER_OFFLINE);
    }
  }

  /**
   * 广播用户状态变更事件给所有好友和群成员
   */
  private void broadcastStatusChange(String userUid, UserEventType eventType) {
    var user = userRepository.getUserByUid(userUid);
    if (user == null)
      return;

    // 收集所有需要通知的 UID（好友 + 群成员）
    Set<String> recipientUids = new LinkedHashSet<>();

    // 好友
    List<String> friendUids = userFriendRepository.getFriendUids(user.getId());
    if (friendUids != null) {
      recipientUids.addAll(friendUids);
    }

    // 同群成员
    UserGroupRepositoryParam membershipParam = new UserGroupRepositoryParam();
    membershipParam.setUserId(user.getId());
    userGroupRepository.getUserGroupList(membershipParam).stream()
        .filter(member -> !member.getUserId().equals(user.getId()))
        .map(UserGroupRepositoryModel::getUserUid)
        .forEach(recipientUids::add);

    if (recipientUids.isEmpty()) {
      return;
    }

    Map<String, String> payload = Map.of(
        "eventType", eventType.name(),
        "userUid", userUid);

    for (String recipientUid : recipientUids) {
      try {
        wsMessageSender.sendUserEvent(recipientUid, payload);
      } catch (Exception e) {
        FWLogUtil.warn("广播状态变更失败: userUid=%s, recipientUid=%s", userUid, recipientUid, e);
      }
    }
  }
}
