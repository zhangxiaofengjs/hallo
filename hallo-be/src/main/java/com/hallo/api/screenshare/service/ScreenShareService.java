package com.hallo.api.screenshare.service;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.hallo.api.common.dto.Message;
import com.hallo.api.common.dto.MessageUserRef;
import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.MessageReadStatus;
import com.hallo.api.common.enums.MessageStatus;
import com.hallo.api.common.enums.ScreenShareStatus;
import com.hallo.api.common.vo.NoticeSegment;
import com.hallo.api.common.vo.MessageSegment;
import com.hallo.api.components.cache.OnlineStatusCache;
import com.hallo.api.components.ws.WsMessageSender;
import com.hallo.api.screenshare.dto.ShareSignalEvent;
import com.hallo.api.screenshare.dto.request.InitiateScreenShareRequest;
import com.hallo.api.screenshare.dto.request.ShareSignalRequest;
import com.hallo.api.screenshare.dto.response.ActiveScreenShareResponse;
import com.hallo.api.screenshare.dto.response.InitiateScreenShareResponse;
import com.hallo.api.screenshare.mapper.ScreenShareMapper;
import com.hallo.api.screenshare.mapper.model.ScreenShareModel;
import com.hallo.api.screenshare.mapper.parameter.ScreenShareParameter;
import com.hallo.api.shared.mapper.model.MessageRepositoryModel;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.shared.repository.UserMessageRepository;
import com.hallo.api.shared.repository.UserRepository;
import com.hallo.fw.context.OnlineUserContext;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.exception.BizException;

import lombok.RequiredArgsConstructor;

/**
 * 屏幕分享服务：信令转发 + 状态落库 + 超时结算（镜像语音通话 VoiceCallService）
 *
 * @author zhangxiaofeng
 * @create 2026年08月28日
 */
@Service
@RequiredArgsConstructor
public class ScreenShareService {
  private static final Logger log = LoggerFactory.getLogger(ScreenShareService.class);
  private static final int INVITING_TIMEOUT_SECONDS = 60;
  private static final int SHARING_TIMEOUT_MINUTES = 15;

  private final ScreenShareMapper screenShareMapper;
  private final UserRepository userRepository;
  private final OnlineUserContext loginUserContext;
  private final OnlineStatusCache onlineStatusCache;
  private final TaskScheduler voiceCallTaskScheduler;
  private final WsMessageSender wsMessageSender;
  private final UserMessageRepository userMessageRepository;

  /**
   * 发起屏幕分享。分享方忙 → 抛异常；观看方忙 → 落 BUSY 并返回 calleeBusy=true；
   * 观看方离线 → 抛异常；否则落 INVITING 记录。
   */
  @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
  public InitiateScreenShareResponse initiate(InitiateScreenShareRequest request) {
    Long sharerId = SecurityContext.getUserId();
    Long viewerId = request.getViewerId();

    if (viewerId == null || viewerId.equals(sharerId)) {
      BizException.throwException("观看方不存在或者不能给自己分享");
    }
    UserRepositoryModel viewer = userRepository.getUserById(viewerId);
    if (viewer == null) {
      BizException.throwException("指定观看方不存在:{}", viewerId);
    }

    if (!isFree(sharerId)) {
      BizException.throwException("您已有分享进行中");
    }

    if (!onlineStatusCache.isOnline(viewer.getUid())) {
      BizException.throwException("对方不在线，无法发起分享");
    }

    if (!isFree(viewerId)) {
      ScreenShareModel busy = new ScreenShareModel()
          .setUid(UUID.randomUUID().toString())
          .setSharerId(sharerId)
          .setViewerId(viewerId)
          .setStatus(ScreenShareStatus.BUSY)
          .setShareToken("")
          .setDurationSeconds(0)
          .setCreatedUserId(sharerId)
          .setUpdatedUserId(sharerId);
      screenShareMapper.add(busy);
      return new InitiateScreenShareResponse(busy.getUid(), "", true);
    }

    String shareUid = UUID.randomUUID().toString();
    String shareToken = generateShareToken();
    ScreenShareModel inviting = new ScreenShareModel()
        .setUid(shareUid)
        .setSharerId(sharerId)
        .setViewerId(viewerId)
        .setStatus(ScreenShareStatus.INVITING)
        .setShareToken(shareToken)
        .setDurationSeconds(0)
        .setCreatedUserId(sharerId)
        .setUpdatedUserId(sharerId);
    screenShareMapper.add(inviting);

    voiceCallTaskScheduler.schedule(() -> safelySettle("邀请超时", () -> settleInviteTimeout(shareUid)),
        Instant.now().plusSeconds(INVITING_TIMEOUT_SECONDS));

    return new InitiateScreenShareResponse(shareUid, shareToken, false);
  }

  /**
   * 查询当前用户进行中的分享（含对端用户），无则返回 null。
   */
  public ActiveScreenShareResponse getActive() {
    Long userId = SecurityContext.getUserId();
    List<ScreenShareModel> active = screenShareMapper.getList(new ScreenShareParameter().setUserId(userId)
        .setStatusList(List.of(ScreenShareStatus.INVITING, ScreenShareStatus.SHARING)));
    if (active.isEmpty()) {
      return null;
    }
    ScreenShareModel share = active.get(0);
    Long peerId = share.getSharerId().equals(userId) ? share.getViewerId() : share.getSharerId();
    UserRepositoryModel peerModel = userRepository.getUserById(peerId);
    if (peerModel == null) {
      return null;
    }
    User peer = loginUserContext.getUser(peerModel.getUid());
    return new ActiveScreenShareResponse(share.getUid(), share.getStatus().getValue(),
        share.getShareToken(), peer);
  }

  /**
   * 分享方发起 WebRTC offer
   */
  public void handleOffer(ShareSignalRequest request, String authenticatedUid) {
    request.setFromUid(authenticatedUid);
    ScreenShareModel share = loadAndValidateToken(request);
    if (share == null) {
      return;
    }
    String sharerUid = resolveUid(share.getSharerId());
    if (!sharerUid.equals(request.getFromUid())) {
      log.warn("屏幕分享信令：offer 发送者角色非法, shareUid={}, fromUid={}", request.getShareUid(), request.getFromUid());
      return;
    }
    if (share.getStatus() == ScreenShareStatus.INVITING) {
      String viewerUid = resolveUid(share.getViewerId());
      push(viewerUid, new ShareSignalEvent()
          .setType("offer")
          .setShareUid(share.getUid())
          .setSdp(request.getSdp())
          .setShareToken(share.getShareToken())
          .setFromUid(sharerUid));
    }
  }

  /**
   * 处理 answer：观看方 → 分享方。INVITING 时原子 0→1 并转发；竞态或非法状态向观看方推 cancel。
   */
  public void handleAnswer(ShareSignalRequest request, String authenticatedUid) {
    request.setFromUid(authenticatedUid);
    ScreenShareModel share = loadAndValidateToken(request);
    if (share == null) {
      return;
    }
    String sharerUid = resolveUid(share.getSharerId());
    String viewerUid = resolveUid(share.getViewerId());
    if (!viewerUid.equals(request.getFromUid())) {
      log.warn("屏幕分享信令：answer 发送者角色非法, shareUid={}, fromUid={}", request.getShareUid(), request.getFromUid());
      return;
    }
    if (share.getStatus() == ScreenShareStatus.INVITING) {
      share.setStatus(ScreenShareStatus.SHARING)
          .setConnectedTime(LocalDateTime.now())
          .setUpdatedUserId(share.getViewerId());
      screenShareMapper.update(share);
      scheduleSharingTimeout(share.getUid());
      push(sharerUid, new ShareSignalEvent()
          .setType("answer")
          .setShareUid(share.getUid())
          .setSdp(request.getSdp()));
    } else {
      push(viewerUid, cancelEvent(share.getUid()));
    }
  }

  /**
   * 处理 reject：观看方 → 分享方。INVITING 时原子 0→3 并通知分享方。
   */
  public void handleReject(ShareSignalRequest request, String authenticatedUid) {
    request.setFromUid(authenticatedUid);
    ScreenShareModel share = loadAndValidateToken(request);
    if (share == null) {
      return;
    }
    String sharerUid = resolveUid(share.getSharerId());
    String viewerUid = resolveUid(share.getViewerId());
    if (!viewerUid.equals(request.getFromUid())) {
      log.warn("屏幕分享信令：reject 发送者角色非法, shareUid={}, fromUid={}", request.getShareUid(), request.getFromUid());
      return;
    }
    if (share.getStatus() == ScreenShareStatus.INVITING) {
      share.setStatus(ScreenShareStatus.REJECTED)
          .setEndedTime(LocalDateTime.now())
          .setUpdatedUserId(share.getViewerId());
      screenShareMapper.update(share);
      persistAndPushShareNotice(share, "rejected");
      push(sharerUid, new ShareSignalEvent().setType("reject").setShareUid(share.getUid()));
    }
  }

  /**
   * 处理 hangup：分享方或被叫方。
   * INVITING + 分享方 → 0→5 + 通知观看方 cancel；INVITING + 观看方 → 0→3 + 通知分享方 reject；
   * SHARING → 1→2（结算时长/原因）+ 通知对端 hangup；终态 → 忽略。
   */
  public void handleHangup(ShareSignalRequest request, String authenticatedUid) {
    request.setFromUid(authenticatedUid);
    ScreenShareModel share = loadAndValidateToken(request);
    if (share == null) {
      return;
    }
    String sharerUid = resolveUid(share.getSharerId());
    String viewerUid = resolveUid(share.getViewerId());
    boolean fromSharer = sharerUid.equals(request.getFromUid());
    boolean fromViewer = viewerUid.equals(request.getFromUid());
    if (!fromSharer && !fromViewer) {
      log.warn("屏幕分享信令：hangup 发送者角色非法, shareUid={}, fromUid={}", request.getShareUid(), request.getFromUid());
      return;
    }
    Long fromUserId = fromSharer ? share.getSharerId() : share.getViewerId();

    if (share.getStatus() == ScreenShareStatus.INVITING) {
      if (fromSharer) {
        share.setStatus(ScreenShareStatus.CANCELLED)
            .setEndedTime(LocalDateTime.now())
            .setUpdatedUserId(fromUserId);
        screenShareMapper.update(share);
        persistAndPushShareNotice(share, "cancelled");
        push(viewerUid, cancelEvent(share.getUid()));
      } else {
        share.setStatus(ScreenShareStatus.REJECTED)
            .setEndedTime(LocalDateTime.now())
            .setUpdatedUserId(fromUserId);
        screenShareMapper.update(share);
        push(sharerUid, new ShareSignalEvent().setType("reject").setShareUid(share.getUid()));
        push(viewerUid, cancelEvent(share.getUid()));
      }
    } else if (share.getStatus() == ScreenShareStatus.SHARING) {
      LocalDateTime now = LocalDateTime.now();
      int duration = share.getConnectedTime() != null
          ? (int) Duration.between(share.getConnectedTime(), now).getSeconds()
          : 0;
      int endReason = Boolean.TRUE.equals(request.getNetworkError()) ? 1 : 0;
      share.setStatus(ScreenShareStatus.ENDED)
          .setEndedTime(now)
          .setDurationSeconds(duration)
          .setEndReason(endReason)
          .setUpdatedUserId(fromUserId);
      screenShareMapper.update(share);
      String otherUid = fromSharer ? viewerUid : sharerUid;
      push(otherUid, new ShareSignalEvent()
          .setType("hangup")
          .setShareUid(share.getUid())
          .setNetworkError(request.getNetworkError()));
    }
  }

  /**
   * 邀请超时结算：0→4（missed），通知双方。
   */
  public void settleInviteTimeout(String shareUid) {
    ScreenShareModel share = screenShareMapper.getList(new ScreenShareParameter().setUid(shareUid))
        .stream().findFirst().orElse(null);
    if (share == null || share.getStatus() != ScreenShareStatus.INVITING) {
      return;
    }
    screenShareMapper.update(share
        .setStatus(ScreenShareStatus.MISSED)
        .setEndedTime(LocalDateTime.now())
        .setUpdatedUserId(0L));
    persistAndPushShareNotice(share, "missed");
    ShareSignalEvent missed = new ShareSignalEvent().setType("missed").setShareUid(shareUid);
    push(resolveUid(share.getSharerId()), missed);
    push(resolveUid(share.getViewerId()), missed);
  }

  /**
   * 共享超时结算：超过 15min 且至少一方离线 → 1→2（endReason=1），在线方收 hangup(networkError)。
   */
  public void settleSharingTimeout(String shareUid) {
    ScreenShareModel share = screenShareMapper.getList(new ScreenShareParameter().setUid(shareUid))
        .stream().findFirst().orElse(null);
    if (share == null || share.getStatus() != ScreenShareStatus.SHARING) {
      return;
    }
    String sharerUid = resolveUid(share.getSharerId());
    String viewerUid = resolveUid(share.getViewerId());
    boolean sharerOffline = sharerUid == null || !onlineStatusCache.isOnline(sharerUid);
    boolean viewerOffline = viewerUid == null || !onlineStatusCache.isOnline(viewerUid);
    if (!sharerOffline && !viewerOffline) {
      scheduleSharingTimeout(shareUid);
      return;
    }
    LocalDateTime now = LocalDateTime.now();
    int duration = share.getConnectedTime() != null
        ? (int) Duration.between(share.getConnectedTime(), now).getSeconds()
        : 0;
    screenShareMapper.update(share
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
      push(viewerUid, hangup);
    } else if (!sharerOffline && viewerOffline) {
      push(sharerUid, hangup);
    }
  }

  /**
   * 启动兜底：结算重启期间丢失定时器的残留 INVITING / SHARING 记录。
   */
  @EventListener(ApplicationReadyEvent.class)
  public void settleTimeoutsOnStartup() {
    LocalDateTime now = LocalDateTime.now();
    for (ScreenShareModel share : screenShareMapper.getList(new ScreenShareParameter()
        .setStatusList(List.of(ScreenShareStatus.INVITING))
        .setCreatedBefore(now.minusSeconds(INVITING_TIMEOUT_SECONDS)))) {
      settleInviteTimeout(share.getUid());
    }
    for (ScreenShareModel share : screenShareMapper.getList(new ScreenShareParameter()
        .setStatusList(List.of(ScreenShareStatus.SHARING))
        .setConnectedBefore(now.minusMinutes(SHARING_TIMEOUT_MINUTES)))) {
      settleSharingTimeout(share.getUid());
    }
  }

  private void scheduleSharingTimeout(String shareUid) {
    voiceCallTaskScheduler.schedule(() -> safelySettle("共享超时", () -> settleSharingTimeout(shareUid)),
        Instant.now().plus(Duration.ofMinutes(SHARING_TIMEOUT_MINUTES)));
  }

  private void safelySettle(String scene, Runnable task) {
    try {
      task.run();
    } catch (Exception e) {
      log.error("屏幕分享{}结算异常", scene, e);
    }
  }

  private ScreenShareModel loadAndValidateToken(ShareSignalRequest request) {
    ScreenShareModel share = screenShareMapper.getList(new ScreenShareParameter().setUid(request.getShareUid()))
        .stream().findFirst().orElse(null);
    if (share == null) {
      log.warn("屏幕分享信令：分享记录不存在, shareUid={}", request.getShareUid());
      return null;
    }
    if (share.getShareToken() == null || !share.getShareToken().equals(request.getShareToken())) {
      log.warn("屏幕分享信令：shareToken 不匹配, shareUid={}", request.getShareUid());
      return null;
    }
    return share;
  }

  /**
   * 用户当前无进行中分享（INVITING/SHARING）的记录为空。
   */
  private boolean isFree(Long userId) {
    return screenShareMapper.getList(new ScreenShareParameter().setUserId(userId)
        .setStatusList(List.of(ScreenShareStatus.INVITING, ScreenShareStatus.SHARING)))
        .isEmpty();
  }

  private String resolveUid(Long userId) {
    if (userId == null) {
      return null;
    }
    UserRepositoryModel user = userRepository.getUserById(userId);
    return user != null ? user.getUid() : null;
  }

  private void push(String uid, ShareSignalEvent event) {
    if (uid == null) {
      return;
    }
    wsMessageSender.sendShareToUser(uid, event);
  }

  private ShareSignalEvent cancelEvent(String shareUid) {
    return new ShareSignalEvent().setType("cancel").setShareUid(shareUid);
  }

  /**
   * 分享结束落一条单聊系统通知（screen-share 的 missed/rejected/cancelled），镜像语音通话。
   *
   * <p>c_read=UNREAD(0) 使其参与未读数计算（仅对 c_to_id=观看方 计未读，分享方不因自己“发送”计未读）；
   * c_status=NORMAL 使其随历史正常加载、会话时间上浮。落库后向双方各推同一条消息，
   * 展示文案由发布方在此生成（双端同一行文案）。
   */
  private void persistAndPushShareNotice(ScreenShareModel share, String outcome) {
    UserRepositoryModel sharer = userRepository.getUserById(share.getSharerId());
    UserRepositoryModel viewer = userRepository.getUserById(share.getViewerId());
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

    wsMessageSender.sendMessageToUser(sharer.getUid(), message);
    wsMessageSender.sendMessageToUser(viewer.getUid(), message);
  }

  private String generateShareToken() {
    byte[] bytes = new byte[32];
    new SecureRandom().nextBytes(bytes);
    return HexFormat.of().formatHex(bytes);
  }
}