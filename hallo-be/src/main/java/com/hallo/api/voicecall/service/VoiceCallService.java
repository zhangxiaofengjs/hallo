package com.hallo.api.voicecall.service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.VoiceCallStatus;
import com.hallo.api.components.ws.WsMessageSender;
import com.hallo.api.shared.mapper.model.VoiceCallRepositoryModel;
import com.hallo.api.shared.mapper.parameter.VoiceCallRepositoryParam;
import com.hallo.api.shared.repository.VoiceCallRepository;
import com.hallo.api.voicecall.dto.VoiceSignalEvent;
import com.hallo.api.voicecall.dto.request.InitiateVoiceCallRequest;
import com.hallo.api.voicecall.dto.request.VoiceSignalRequest;
import com.hallo.api.voicecall.dto.response.ActiveVoiceCallResponse;
import com.hallo.api.voicecall.dto.response.InitiateVoiceCallResponse;
import com.hallo.api.voicecall.dto.response.RecentVoiceCallResponse;
import com.hallo.api.voicecall.settle.VoiceCallSettler;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.context.UserCache;
import com.hallo.fw.exception.BizException;
import com.hallo.fw.util.SecureUtil;

import lombok.RequiredArgsConstructor;

/**
 * 语音通话服务：信令转发 + 状态落库 + 超时结算
 *
 * @author zhangxiaofeng
 * @create 2026年08月20日
 */
@Service
@RequiredArgsConstructor
public class VoiceCallService {
  private static final Logger log = LoggerFactory.getLogger(VoiceCallService.class);
  private static final int RECENT_LIMIT = 20;

  private final VoiceCallRepository voiceCallRepository;
  private final UserCache userCache;
  private final WsMessageSender wsMessageSender;
  private final VoiceCallSettler voiceCallSettler;

  /**
   * 发起通话。主叫忙 → 抛异常；被叫忙 → 落 BUSY 记录并返回 calleeBusy=true；否则落 RINGING 记录。
   * 防止两个用户同时发起通话时，都通过"对方空闲"检查。SERIALIZABLE 保证两个并发请求排队执行，
   * 第二个请求会看到第一个已创建的通话记录，从而被拒绝
   */
  @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
  public InitiateVoiceCallResponse initiate(InitiateVoiceCallRequest request) {
    Long callerId = SecurityContext.getUserId();
    Long calleeId = request.getCalleeId();

    if (calleeId == null || calleeId.equals(callerId)) {
      BizException.throwException("被叫不存在或者不能和自己通话");
    }
    User callee = userCache.getUser(calleeId);
    if (callee == null) {
      BizException.throwException("指定被叫用户不存在:{}", calleeId);
    }

    if (!voiceCallRepository.getList(new VoiceCallRepositoryParam().setUserId(callerId)
        .setStatusList(List.of(VoiceCallStatus.RINGING, VoiceCallStatus.CONNECTED)))
        .isEmpty()) {
      BizException.throwException("您已有通话进行中");
    }

    if (!voiceCallRepository.getList(new VoiceCallRepositoryParam().setUserId(calleeId)
        .setStatusList(List.of(VoiceCallStatus.RINGING, VoiceCallStatus.CONNECTED)))
        .isEmpty()) {
      // 对方忙，仅仅存一个通话拨号忙的记录
      VoiceCallRepositoryModel busy = new VoiceCallRepositoryModel()
          .setUid(UUID.randomUUID().toString())
          .setCallerId(callerId)
          .setCalleeId(calleeId)
          .setStatus(VoiceCallStatus.BUSY)
          .setCallToken("")
          .setDurationSeconds(0)
          .setCreatedUserId(callerId)
          .setUpdatedUserId(callerId);
      voiceCallRepository.add(busy);
      return new InitiateVoiceCallResponse(busy.getUid(), "", true);
    }

    // 保存当前呼叫记录, 正在振铃
    String callUid = UUID.randomUUID().toString();
    String callToken = SecureUtil.randomHex(32);
    VoiceCallRepositoryModel ringing = new VoiceCallRepositoryModel()
        .setUid(callUid)
        .setCallerId(callerId)
        .setCalleeId(calleeId)
        .setStatus(VoiceCallStatus.RINGING)
        .setCallToken(callToken)
        .setDurationSeconds(0)
        .setCreatedUserId(callerId)
        .setUpdatedUserId(callerId);
    voiceCallRepository.add(ringing);

    // 启动兜底的响铃检测，避免无限制
    voiceCallSettler.scheduleRingingTimeout(callUid);

    return new InitiateVoiceCallResponse(callUid, callToken, false);
  }

  /**
   * 查询当前用户进行中的通话（含对端用户），无则返回 null。
   */
  public ActiveVoiceCallResponse getActive() {
    Long userId = SecurityContext.getUserId();
    List<VoiceCallRepositoryModel> active = voiceCallRepository.getList(new VoiceCallRepositoryParam()
        .setUserId(userId)
        .setStatusList(List.of(VoiceCallStatus.RINGING, VoiceCallStatus.CONNECTED)));
    if (active.isEmpty()) {
      return null;
    }
    VoiceCallRepositoryModel call = active.get(0);
    Long peerId = call.getCallerId().equals(userId) ? call.getCalleeId() : call.getCallerId();
    User peer = userCache.getUser(peerId);
    if (peer == null) {
      return null;
    }
    return new ActiveVoiceCallResponse(call.getUid(), call.getStatus().getValue(),
        call.getCallToken(), peer);
  }

  /**
   * 查询与指定对端最近的通话记录。
   */
  public List<RecentVoiceCallResponse> getRecent(String peerUid) {
    Long userId = SecurityContext.getUserId();
    User peer = userCache.getUser(peerUid);
    if (peer == null) {
      BizException.throwException("指定用户不存在:{}", peerUid);
    }
    List<VoiceCallRepositoryModel> calls = voiceCallRepository.getList(new VoiceCallRepositoryParam()
        .setUserId(userId)
        .setPeerId(peer.getId())
        .setLimit(RECENT_LIMIT));
    return calls.stream().map(c -> new RecentVoiceCallResponse(
        c.getUid(),
        c.getStatus().getValue(),
        c.getEndReason(),
        c.getDurationSeconds(),
        c.getCreatedTime().toString())).collect(Collectors.toList());
  }

  /**
   * 主叫发起 WebRTC offer
   */
  public void handleOffer(VoiceSignalRequest request, String authenticatedUid) {
    request.setFromUid(authenticatedUid);
    VoiceCallRepositoryModel call = loadAndValidateToken(request);
    if (call == null) {
      return;
    }
    User caller = userCache.getUser(call.getCallerId());
    String callerUid = caller != null ? caller.getUid() : null;
    if (!callerUid.equals(request.getFromUid())) {
      log.warn("语音信令：offer 发送者角色非法, callUid={}, fromUid={}", request.getCallUid(), request.getFromUid());
      return;
    }
    if (call.getStatus() == VoiceCallStatus.RINGING) {
      // 给对方推送振铃消息
      User callee = userCache.getUser(call.getCalleeId());
      String calleeUid = callee != null ? callee.getUid() : null;
      wsMessageSender.sendVoiceEvent(calleeUid, new VoiceSignalEvent()
          .setType("offer")
          .setCallUid(call.getUid())
          .setSdp(request.getSdp())
          .setCallToken(call.getCallToken())
          .setFromUid(callerUid));
    }
  }

  /**
   * 处理 answer：被叫 → 主叫。RINGING 时原子 0→1 并转发；竞态或非法状态时向被叫推 cancel。
   */
  public void handleAnswer(VoiceSignalRequest request, String authenticatedUid) {
    request.setFromUid(authenticatedUid);
    VoiceCallRepositoryModel call = loadAndValidateToken(request);
    if (call == null) {
      return;
    }
    User caller = userCache.getUser(call.getCallerId());
    String callerUid = caller != null ? caller.getUid() : null;
    User callee = userCache.getUser(call.getCalleeId());
    String calleeUid = callee != null ? callee.getUid() : null;
    if (!calleeUid.equals(request.getFromUid())) {
      log.warn("语音信令：answer 发送者角色非法, callUid={}, fromUid={}", request.getCallUid(), request.getFromUid());
      return;
    }
    if (call.getStatus() == VoiceCallStatus.RINGING) {
      call.setStatus(VoiceCallStatus.CONNECTED)
          .setConnectedTime(LocalDateTime.now())
          .setUpdatedUserId(call.getCalleeId());
      voiceCallRepository.update(call);
      voiceCallSettler.scheduleConnectedTimeout(call.getUid());
      wsMessageSender.sendVoiceEvent(callerUid, new VoiceSignalEvent()
          .setType("answer")
          .setCallUid(call.getUid())
          .setSdp(request.getSdp()));
    } else {
      wsMessageSender.sendVoiceEvent(calleeUid, new VoiceSignalEvent().setType("cancel").setCallUid(call.getUid()));
    }
  }

  /**
   * 处理 reject：被叫 → 主叫。RINGING 时原子 0→3 并通知主叫。
   */
  public void handleReject(VoiceSignalRequest request, String authenticatedUid) {
    request.setFromUid(authenticatedUid);
    VoiceCallRepositoryModel call = loadAndValidateToken(request);
    if (call == null) {
      return;
    }
    User caller = userCache.getUser(call.getCallerId());
    String callerUid = caller != null ? caller.getUid() : null;
    User callee = userCache.getUser(call.getCalleeId());
    String calleeUid = callee != null ? callee.getUid() : null;
    if (!calleeUid.equals(request.getFromUid())) {
      log.warn("语音信令：reject 发送者角色非法, callUid={}, fromUid={}", request.getCallUid(), request.getFromUid());
      return;
    }
    if (call.getStatus() == VoiceCallStatus.RINGING) {
      call.setStatus(VoiceCallStatus.REJECTED)
          .setEndedTime(LocalDateTime.now())
          .setUpdatedUserId(call.getCalleeId());
      voiceCallRepository.update(call);
      voiceCallSettler.persistAndPushCallNotice(call, "rejected");
      wsMessageSender.sendVoiceEvent(callerUid, new VoiceSignalEvent().setType("reject").setCallUid(call.getUid()));
    }
  }

  /**
   * 处理 hangup：主叫或被叫。
   * RINGING + 主叫 → 0→5 + 通知被叫 cancel；RINGING + 被叫 → 0→3 + 通知主叫 reject；
   * CONNECTED → 1→2（结算时长/原因）+ 通知对端 hangup；终态 → 忽略。
   */
  public void handleHangup(VoiceSignalRequest request, String authenticatedUid) {
    request.setFromUid(authenticatedUid);
    VoiceCallRepositoryModel call = loadAndValidateToken(request);
    if (call == null) {
      return;
    }
    User caller = userCache.getUser(call.getCallerId());
    String callerUid = caller != null ? caller.getUid() : null;
    User callee = userCache.getUser(call.getCalleeId());
    String calleeUid = callee != null ? callee.getUid() : null;
    boolean fromCaller = callerUid.equals(request.getFromUid());
    boolean fromCallee = calleeUid.equals(request.getFromUid());
    if (!fromCaller && !fromCallee) {
      log.warn("语音信令：hangup 发送者角色非法, callUid={}, fromUid={}", request.getCallUid(), request.getFromUid());
      return;
    }
    Long fromUserId = fromCaller ? call.getCallerId() : call.getCalleeId();

    if (call.getStatus() == VoiceCallStatus.RINGING) {
      if (fromCaller) {
        call.setStatus(VoiceCallStatus.CANCELLED)
            .setEndedTime(LocalDateTime.now())
            .setUpdatedUserId(fromUserId);
        voiceCallRepository.update(call);
        voiceCallSettler.persistAndPushCallNotice(call, "cancelled");
        wsMessageSender.sendVoiceEvent(calleeUid, new VoiceSignalEvent().setType("cancel").setCallUid(call.getUid()));
      } else {
        call.setStatus(VoiceCallStatus.REJECTED)
            .setEndedTime(LocalDateTime.now())
            .setUpdatedUserId(fromUserId);
        voiceCallRepository.update(call);
        wsMessageSender.sendVoiceEvent(callerUid, new VoiceSignalEvent().setType("reject").setCallUid(call.getUid()));
        wsMessageSender.sendVoiceEvent(calleeUid, new VoiceSignalEvent().setType("cancel").setCallUid(call.getUid()));
      }
    } else if (call.getStatus() == VoiceCallStatus.CONNECTED) {
      LocalDateTime now = LocalDateTime.now();
      int duration = call.getConnectedTime() != null
          ? (int) Duration.between(call.getConnectedTime(), now).getSeconds()
          : 0;
      int endReason = Boolean.TRUE.equals(request.getNetworkError()) ? 1 : 0;
      call.setStatus(VoiceCallStatus.ENDED)
          .setEndedTime(now)
          .setDurationSeconds(duration)
          .setEndReason(endReason)
          .setUpdatedUserId(fromUserId);
      voiceCallRepository.update(call);
      String otherUid = fromCaller ? calleeUid : callerUid;
      wsMessageSender.sendVoiceEvent(otherUid, new VoiceSignalEvent()
          .setType("hangup")
          .setCallUid(call.getUid())
          .setNetworkError(request.getNetworkError()));
    }
  }

  private VoiceCallRepositoryModel loadAndValidateToken(VoiceSignalRequest request) {
    VoiceCallRepositoryModel call = voiceCallRepository.getList(new VoiceCallRepositoryParam()
        .setUid(request.getCallUid()))
        .stream().findFirst().orElse(null);
    if (call == null) {
      log.warn("语音信令：通话记录不存在, callUid={}", request.getCallUid());
      return null;
    }
    if (call.getCallToken() == null || !call.getCallToken().equals(request.getCallToken())) {
      log.warn("语音信令：callToken 不匹配, callUid={}", request.getCallUid());
      return null;
    }
    return call;
  }
}
