package com.hallo.api.screenshare.settle;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Component;

import com.hallo.api.common.dto.Message;
import com.hallo.api.common.dto.MessageUserRef;
import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.MessageReadStatus;
import com.hallo.api.common.enums.MessageStatus;
import com.hallo.api.common.enums.ScreenShareStatus;
import com.hallo.api.common.vo.MessageSegment;
import com.hallo.api.common.vo.NoticeSegment;
import com.hallo.api.components.ws.WsMessageSender;
import com.hallo.api.screenshare.dto.ShareSignalEvent;
import com.hallo.api.shared.mapper.model.MessageRepositoryModel;
import com.hallo.api.shared.mapper.model.ScreenShareRepositoryModel;
import com.hallo.api.shared.mapper.parameter.ScreenShareRepositoryParam;
import com.hallo.api.shared.repository.ScreenShareRepository;
import com.hallo.api.shared.repository.UserMessageRepository;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.context.SpaceScope;
import com.hallo.fw.context.UserCache;

import lombok.RequiredArgsConstructor;

/**
 * 屏幕分享超时结算：状态落库 + 通知推送。供 service 的定时任务与启动兜底共用（非 service 组件）。
 *
 * @author zhangxiaofeng
 */
@Component
@RequiredArgsConstructor
public class ScreenShareSettler {
  private static final Logger log = LoggerFactory.getLogger(ScreenShareSettler.class);
  private static final int INVITING_TIMEOUT_SECONDS = 180;
  private static final int SHARING_TIMEOUT_MINUTES = 15;

  private final ScreenShareRepository screenShareRepository;
  private final UserCache userCache;
  private final TaskScheduler screenshareTaskScheduler;
  private final WsMessageSender wsMessageSender;
  private final UserMessageRepository userMessageRepository;

  public void scheduleInviteTimeout(String shareUid) {
    SpaceScope scope = SpaceContext.current();
    screenshareTaskScheduler.schedule(
        () -> SpaceContext.runWith(scope, () -> safelySettle("邀请超时", () -> settleInviteTimeout(shareUid))),
        Instant.now().plusSeconds(INVITING_TIMEOUT_SECONDS));
  }

  public void scheduleSharingTimeout(String shareUid) {
    SpaceScope scope = SpaceContext.current();
    screenshareTaskScheduler.schedule(
        () -> SpaceContext.runWith(scope, () -> safelySettle("共享超时", () -> settleSharingTimeout(shareUid))),
        Instant.now().plus(Duration.ofMinutes(SHARING_TIMEOUT_MINUTES)));
  }

  /**
   * 结算当前空间内重启期间丢失定时器的残留 INVITING / SHARING 记录。
   * 由 StartupSettleRunner 逐空间回放 SpaceContext 后调用。
   */
  public void settleTimeoutsForCurrentSpace(LocalDateTime now) {
    for (ScreenShareRepositoryModel share : screenShareRepository.getList(new ScreenShareRepositoryParam()
        .setStatusList(List.of(ScreenShareStatus.INVITING))
        .setCreatedBefore(now.minusSeconds(INVITING_TIMEOUT_SECONDS)))) {
      settleInviteTimeout(share.getUid());
    }
    for (ScreenShareRepositoryModel share : screenShareRepository.getList(new ScreenShareRepositoryParam()
        .setStatusList(List.of(ScreenShareStatus.SHARING))
        .setConnectedBefore(now.minusMinutes(SHARING_TIMEOUT_MINUTES)))) {
      settleSharingTimeout(share.getUid());
    }
  }

  /**
   * 邀请超时结算：0→4（missed），通知双方。
   */
  public void settleInviteTimeout(String shareUid) {
    ScreenShareRepositoryModel share = screenShareRepository.getList(new ScreenShareRepositoryParam()
        .setUid(shareUid))
        .stream().findFirst().orElse(null);
    if (share == null || share.getStatus() != ScreenShareStatus.INVITING) {
      return;
    }
    screenShareRepository.update(share
        .setStatus(ScreenShareStatus.MISSED)
        .setEndedTime(LocalDateTime.now())
        .setUpdatedUserId(0L));
    persistAndPushShareNotice(share, "missed");
    ShareSignalEvent missed = new ShareSignalEvent().setType("missed").setShareUid(shareUid);
    User sharer = userCache.getUser(share.getSharerId());
    wsMessageSender.sendScreenShareEvent(sharer != null ? sharer.getUid() : null, missed);
    User viewer = userCache.getUser(share.getViewerId());
    wsMessageSender.sendScreenShareEvent(viewer != null ? viewer.getUid() : null, missed);
  }

  /**
   * 共享超时结算：超过 15min 且至少一方离线 → 1→2（endReason=1），在线方收 hangup(networkError)。
   */
  public void settleSharingTimeout(String shareUid) {
    ScreenShareRepositoryModel share = screenShareRepository.getList(new ScreenShareRepositoryParam()
        .setUid(shareUid))
        .stream().findFirst().orElse(null);
    if (share == null || share.getStatus() != ScreenShareStatus.SHARING) {
      return;
    }
    User sharer = userCache.getUser(share.getSharerId());
    String sharerUid = sharer != null ? sharer.getUid() : null;
    User viewer = userCache.getUser(share.getViewerId());
    String viewerUid = viewer != null ? viewer.getUid() : null;
    boolean sharerOffline = sharerUid == null || !userCache.isOnline(sharerUid);
    boolean viewerOffline = viewerUid == null || !userCache.isOnline(viewerUid);
    if (!sharerOffline && !viewerOffline) {
      scheduleSharingTimeout(shareUid);
      return;
    }
    LocalDateTime now = LocalDateTime.now();
    int duration = share.getConnectedTime() != null
        ? (int) Duration.between(share.getConnectedTime(), now).getSeconds()
        : 0;
    screenShareRepository.update(share
        .setStatus(ScreenShareStatus.ENDED)
        .setEndedTime(now)
        .setDurationSeconds(duration)
        .setEndReason(1)
        .setUpdatedUserId(0L));
    ShareSignalEvent hangup = new ShareSignalEvent()
        .setType("hangup")
        .setShareUid(shareUid)
        .setNetworkError(true);
    if (sharerOffline && !viewerOffline) {
      wsMessageSender.sendScreenShareEvent(viewerUid, hangup);
    } else if (!sharerOffline && viewerOffline) {
      wsMessageSender.sendScreenShareEvent(sharerUid, hangup);
    }
  }

  private void safelySettle(String scene, Runnable task) {
    try {
      task.run();
    } catch (Exception e) {
      log.error("屏幕分享{}结算异常", scene, e);
    }
  }

  /**
   * 分享结束落一条单聊系统通知（screen-share 的 missed/rejected/cancelled），镜像语音通话。
   */
  public void persistAndPushShareNotice(ScreenShareRepositoryModel share, String outcome) {
    User sharer = userCache.getUser(share.getSharerId());
    User viewer = userCache.getUser(share.getViewerId());
    if (sharer == null || viewer == null) {
      log.warn("屏幕分享落通知失败：用户不存在, shareUid={}", share.getUid());
      return;
    }

    String text = switch (outcome) {
      case "missed" -> "屏幕分享未接听";
      case "rejected" -> "屏幕分享已拒绝";
      case "cancelled" -> "屏幕分享已取消";
      default -> "屏幕分享已结束";
    };
    List<MessageSegment> content = List.of(new NoticeSegment(text));
    MessageRepositoryModel model = new MessageRepositoryModel()
        .setFromId(share.getSharerId())
        .setToId(share.getViewerId())
        .setContent(content)
        .setThreadId(null)
        .setStatus(MessageStatus.NORMAL.getValue())
        .setRead(MessageReadStatus.UNREAD.getValue())
        .setCreatedUserId(share.getSharerId())
        .setUpdatedUserId(share.getSharerId());
    userMessageRepository.add(model);

    Message message = new Message();
    message.setId(model.getId());
    message.setFrom(MessageUserRef.of(sharer));
    message.setTo(MessageUserRef.of(viewer));
    message.setContent(content);
    message.setStatus(MessageStatus.NORMAL.getValue());
    message.setRead(MessageReadStatus.UNREAD.getValue());
    message.setTimestamp(System.currentTimeMillis());

    wsMessageSender.sendMessageEvent(sharer.getUid(), message);
    wsMessageSender.sendMessageEvent(viewer.getUid(), message);
  }
}
