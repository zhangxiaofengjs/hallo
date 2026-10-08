package com.hallo.api.screenshare.service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.ScreenShareStatus;
import com.hallo.api.components.ws.WsMessageSender;
import com.hallo.api.screenshare.dto.ShareSignalEvent;
import com.hallo.api.screenshare.dto.request.InitiateScreenShareRequest;
import com.hallo.api.screenshare.dto.request.ShareSignalRequest;
import com.hallo.api.screenshare.dto.response.ActiveScreenShareResponse;
import com.hallo.api.screenshare.dto.response.InitiateScreenShareResponse;
import com.hallo.api.screenshare.settle.ScreenShareSettler;
import com.hallo.api.shared.mapper.model.ScreenShareRepositoryModel;
import com.hallo.api.shared.mapper.parameter.ScreenShareRepositoryParam;
import com.hallo.api.shared.repository.ScreenShareRepository;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.context.UserCache;
import com.hallo.fw.exception.BizException;
import com.hallo.fw.util.SecureUtil;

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

  private final ScreenShareRepository screenShareRepository;
  private final UserCache userCache;
  private final WsMessageSender wsMessageSender;
  private final ScreenShareSettler screenShareSettler;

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
    User viewer = userCache.getUser(viewerId);
    if (viewer == null) {
      BizException.throwException("指定观看方不存在:{}", viewerId);
    }

    if (!isFree(sharerId)) {
      BizException.throwException("您已有分享进行中");
    }

    if (!userCache.isOnline(viewer.getUid())) {
      BizException.throwException("对方不在线，无法发起分享");
    }

    if (!isFree(viewerId)) {
      ScreenShareRepositoryModel busy = new ScreenShareRepositoryModel()
          .setUid(UUID.randomUUID().toString())
          .setSharerId(sharerId)
          .setViewerId(viewerId)
          .setStatus(ScreenShareStatus.BUSY)
          .setShareToken("")
          .setDurationSeconds(0)
          .setCreatedUserId(sharerId)
          .setUpdatedUserId(sharerId);
      screenShareRepository.add(busy);
      return new InitiateScreenShareResponse(busy.getUid(), "", true);
    }

    String shareUid = UUID.randomUUID().toString();
    String shareToken = SecureUtil.randomHex(32);
    ScreenShareRepositoryModel inviting = new ScreenShareRepositoryModel()
        .setUid(shareUid)
        .setSharerId(sharerId)
        .setViewerId(viewerId)
        .setStatus(ScreenShareStatus.INVITING)
        .setShareToken(shareToken)
        .setDurationSeconds(0)
        .setCreatedUserId(sharerId)
        .setUpdatedUserId(sharerId);
    screenShareRepository.add(inviting);

    screenShareSettler.scheduleInviteTimeout(shareUid);

    return new InitiateScreenShareResponse(shareUid, shareToken, false);
  }

  /**
   * 查询当前用户进行中的分享（含对端用户），无则返回 null。
   */
  public ActiveScreenShareResponse getActive() {
    Long userId = SecurityContext.getUserId();
    List<ScreenShareRepositoryModel> active = screenShareRepository.getList(new ScreenShareRepositoryParam()
        .setUserId(userId)
        .setStatusList(List.of(ScreenShareStatus.INVITING, ScreenShareStatus.SHARING)));
    if (active.isEmpty()) {
      return null;
    }
    ScreenShareRepositoryModel share = active.get(0);
    Long peerId = share.getSharerId().equals(userId) ? share.getViewerId() : share.getSharerId();
    User peer = userCache.getUser(peerId);
    if (peer == null) {
      return null;
    }
    return new ActiveScreenShareResponse(share.getUid(), share.getStatus().getValue(),
        share.getShareToken(), peer);
  }

  /**
   * 分享方发起 WebRTC offer
   */
  public void handleOffer(ShareSignalRequest request, String authenticatedUid) {
    request.setFromUid(authenticatedUid);
    ScreenShareRepositoryModel share = loadAndValidateToken(request);
    if (share == null) {
      return;
    }
    User sharer = userCache.getUser(share.getSharerId());
    String sharerUid = sharer != null ? sharer.getUid() : null;
    if (!sharerUid.equals(request.getFromUid())) {
      log.warn("屏幕分享信令：offer 发送者角色非法, shareUid={}, fromUid={}", request.getShareUid(), request.getFromUid());
      return;
    }
    if (share.getStatus() == ScreenShareStatus.INVITING) {
      User viewer = userCache.getUser(share.getViewerId());
      String viewerUid = viewer != null ? viewer.getUid() : null;
      wsMessageSender.sendScreenShareEvent(viewerUid, new ShareSignalEvent()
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
    ScreenShareRepositoryModel share = loadAndValidateToken(request);
    if (share == null) {
      return;
    }
    User sharer = userCache.getUser(share.getSharerId());
    String sharerUid = sharer != null ? sharer.getUid() : null;
    User viewer = userCache.getUser(share.getViewerId());
    String viewerUid = viewer != null ? viewer.getUid() : null;
    if (!viewerUid.equals(request.getFromUid())) {
      log.warn("屏幕分享信令：answer 发送者角色非法, shareUid={}, fromUid={}", request.getShareUid(), request.getFromUid());
      return;
    }
    if (share.getStatus() == ScreenShareStatus.INVITING) {
      share.setStatus(ScreenShareStatus.SHARING)
          .setConnectedTime(LocalDateTime.now())
          .setUpdatedUserId(share.getViewerId());
      screenShareRepository.update(share);
      screenShareSettler.scheduleSharingTimeout(share.getUid());
      wsMessageSender.sendScreenShareEvent(sharerUid, new ShareSignalEvent()
          .setType("answer")
          .setShareUid(share.getUid())
          .setSdp(request.getSdp()));
    } else {
      wsMessageSender.sendScreenShareEvent(viewerUid, new ShareSignalEvent().setType("cancel").setShareUid(share.getUid()));
    }
  }

  /**
   * 处理 reject：观看方 → 分享方。INVITING 时原子 0→3 并通知分享方。
   */
  public void handleReject(ShareSignalRequest request, String authenticatedUid) {
    request.setFromUid(authenticatedUid);
    ScreenShareRepositoryModel share = loadAndValidateToken(request);
    if (share == null) {
      return;
    }
    User sharer = userCache.getUser(share.getSharerId());
    String sharerUid = sharer != null ? sharer.getUid() : null;
    User viewer = userCache.getUser(share.getViewerId());
    String viewerUid = viewer != null ? viewer.getUid() : null;
    if (!viewerUid.equals(request.getFromUid())) {
      log.warn("屏幕分享信令：reject 发送者角色非法, shareUid={}, fromUid={}", request.getShareUid(), request.getFromUid());
      return;
    }
    if (share.getStatus() == ScreenShareStatus.INVITING) {
      share.setStatus(ScreenShareStatus.REJECTED)
          .setEndedTime(LocalDateTime.now())
          .setUpdatedUserId(share.getViewerId());
      screenShareRepository.update(share);
      screenShareSettler.persistAndPushShareNotice(share, "rejected");
      wsMessageSender.sendScreenShareEvent(sharerUid, new ShareSignalEvent().setType("reject").setShareUid(share.getUid()));
    }
  }

  /**
   * 处理 hangup：分享方或被叫方。
   * INVITING + 分享方 → 0→5 + 通知观看方 cancel；INVITING + 观看方 → 0→3 + 通知分享方 reject；
   * SHARING → 1→2（结算时长/原因）+ 通知对端 hangup；终态 → 忽略。
   */
  public void handleHangup(ShareSignalRequest request, String authenticatedUid) {
    request.setFromUid(authenticatedUid);
    ScreenShareRepositoryModel share = loadAndValidateToken(request);
    if (share == null) {
      return;
    }
    User sharer = userCache.getUser(share.getSharerId());
    String sharerUid = sharer != null ? sharer.getUid() : null;
    User viewer = userCache.getUser(share.getViewerId());
    String viewerUid = viewer != null ? viewer.getUid() : null;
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
        screenShareRepository.update(share);
        screenShareSettler.persistAndPushShareNotice(share, "cancelled");
        wsMessageSender.sendScreenShareEvent(viewerUid, new ShareSignalEvent().setType("cancel").setShareUid(share.getUid()));
      } else {
        share.setStatus(ScreenShareStatus.REJECTED)
            .setEndedTime(LocalDateTime.now())
            .setUpdatedUserId(fromUserId);
        screenShareRepository.update(share);
        wsMessageSender.sendScreenShareEvent(sharerUid, new ShareSignalEvent().setType("reject").setShareUid(share.getUid()));
        wsMessageSender.sendScreenShareEvent(viewerUid, new ShareSignalEvent().setType("cancel").setShareUid(share.getUid()));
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
      screenShareRepository.update(share);
      String otherUid = fromSharer ? viewerUid : sharerUid;
      wsMessageSender.sendScreenShareEvent(otherUid, new ShareSignalEvent()
          .setType("hangup")
          .setShareUid(share.getUid())
          .setNetworkError(request.getNetworkError()));
    }
  }

  private ScreenShareRepositoryModel loadAndValidateToken(ShareSignalRequest request) {
    ScreenShareRepositoryModel share = screenShareRepository.getList(new ScreenShareRepositoryParam()
        .setUid(request.getShareUid()))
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
    return screenShareRepository.getList(new ScreenShareRepositoryParam()
        .setUserId(userId)
        .setStatusList(List.of(ScreenShareStatus.INVITING, ScreenShareStatus.SHARING)))
        .isEmpty();
  }
}
