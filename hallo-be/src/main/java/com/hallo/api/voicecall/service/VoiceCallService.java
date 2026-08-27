package com.hallo.api.voicecall.service;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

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
import com.hallo.api.common.enums.VoiceCallStatus;
import com.hallo.api.common.vo.MessageSegment;
import com.hallo.api.common.vo.NoticeSegment;
import com.hallo.api.components.cache.OnlineStatusCache;
import com.hallo.api.components.ws.WsMessageSender;
import com.hallo.api.shared.mapper.model.MessageRepositoryModel;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.shared.repository.UserMessageRepository;
import com.hallo.api.shared.repository.UserRepository;
import com.hallo.api.voicecall.dto.VoiceSignalEvent;
import com.hallo.api.voicecall.dto.request.InitiateVoiceCallRequest;
import com.hallo.api.voicecall.dto.request.VoiceSignalRequest;
import com.hallo.api.voicecall.dto.response.ActiveVoiceCallResponse;
import com.hallo.api.voicecall.dto.response.InitiateVoiceCallResponse;
import com.hallo.api.voicecall.dto.response.RecentVoiceCallResponse;
import com.hallo.api.voicecall.mapper.VoiceCallMapper;
import com.hallo.api.voicecall.mapper.model.VoiceCallModel;
import com.hallo.api.voicecall.mapper.parameter.VoiceCallParameter;
import com.hallo.fw.context.OnlineUserContext;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.exception.BizException;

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
  private static final int RINGING_TIMEOUT_SECONDS = 60;
  private static final int CONNECTED_TIMEOUT_MINUTES = 15;

  private final VoiceCallMapper voiceCallMapper;
  private final UserRepository userRepository;
  private final OnlineUserContext loginUserContext;
  private final OnlineStatusCache onlineStatusCache;
  private final TaskScheduler voiceCallTaskScheduler;
  private final WsMessageSender wsMessageSender;
  private final UserMessageRepository userMessageRepository;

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
    UserRepositoryModel callee = userRepository.getUserById(calleeId);
    if (callee == null) {
      BizException.throwException("指定被叫用户不存在:{}", calleeId);
    }

    if (!voiceCallMapper.getList(new VoiceCallParameter().setUserId(callerId)
        .setStatusList(List.of(VoiceCallStatus.RINGING, VoiceCallStatus.CONNECTED)))
        .isEmpty()) {
      BizException.throwException("您已有通话进行中");
    }

    if (!voiceCallMapper.getList(new VoiceCallParameter().setUserId(calleeId)
        .setStatusList(List.of(VoiceCallStatus.RINGING, VoiceCallStatus.CONNECTED)))
        .isEmpty()) {
      // 对方忙，仅仅存一个通话拨号忙的记录
      VoiceCallModel busy = new VoiceCallModel()
          .setUid(UUID.randomUUID().toString())
          .setCallerId(callerId)
          .setCalleeId(calleeId)
          .setStatus(VoiceCallStatus.BUSY)
          .setCallToken("")
          .setDurationSeconds(0)
          .setCreatedUserId(callerId)
          .setUpdatedUserId(callerId);
      voiceCallMapper.add(busy);
      return new InitiateVoiceCallResponse(busy.getUid(), "", true);
    }

    // 保存当前呼叫记录, 正在振铃
    String callUid = UUID.randomUUID().toString();
    String callToken = generateCallToken();
    VoiceCallModel ringing = new VoiceCallModel()
        .setUid(callUid)
        .setCallerId(callerId)
        .setCalleeId(calleeId)
        .setStatus(VoiceCallStatus.RINGING)
        .setCallToken(callToken)
        .setDurationSeconds(0)
        .setCreatedUserId(callerId)
        .setUpdatedUserId(callerId);
    voiceCallMapper.add(ringing);

    // 启动兜底的响铃检测，避免无限制
    voiceCallTaskScheduler.schedule(() -> safelySettle("振铃超时", () -> settleRingingTimeout(callUid)),
        Instant.now().plusSeconds(RINGING_TIMEOUT_SECONDS));

    return new InitiateVoiceCallResponse(callUid, callToken, false);
  }

  /**
   * 查询当前用户进行中的通话（含对端用户），无则返回 null。
   */
  public ActiveVoiceCallResponse getActive() {
    Long userId = SecurityContext.getUserId();
    List<VoiceCallModel> active = voiceCallMapper.getList(new VoiceCallParameter().setUserId(userId)
        .setStatusList(List.of(VoiceCallStatus.RINGING, VoiceCallStatus.CONNECTED)));
    if (active.isEmpty()) {
      return null;
    }
    VoiceCallModel call = active.get(0);
    Long peerId = call.getCallerId().equals(userId) ? call.getCalleeId() : call.getCallerId();
    UserRepositoryModel peerModel = userRepository.getUserById(peerId);
    if (peerModel == null) {
      return null;
    }
    User peer = loginUserContext.getUser(peerModel.getUid());
    return new ActiveVoiceCallResponse(call.getUid(), call.getStatus().getValue(),
        call.getCallToken(), peer);
  }

  /**
   * 查询与指定对端最近的通话记录。
   */
  public List<RecentVoiceCallResponse> getRecent(String peerUid) {
    Long userId = SecurityContext.getUserId();
    UserRepositoryModel peer = userRepository.getUserByUid(peerUid);
    if (peer == null) {
      BizException.throwException("指定用户不存在:{}", peerUid);
    }
    List<VoiceCallModel> calls = voiceCallMapper.getList(new VoiceCallParameter()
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
    VoiceCallModel call = loadAndValidateToken(request);
    if (call == null) {
      return;
    }
    String callerUid = resolveUid(call.getCallerId());
    if (!callerUid.equals(request.getFromUid())) {
      log.warn("语音信令：offer 发送者角色非法, callUid={}, fromUid={}", request.getCallUid(), request.getFromUid());
      return;
    }
    if (call.getStatus() == VoiceCallStatus.RINGING) {
      // 给对方推送振铃消息
      String calleeUid = resolveUid(call.getCalleeId());
      push(calleeUid, new VoiceSignalEvent()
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
    VoiceCallModel call = loadAndValidateToken(request);
    if (call == null) {
      return;
    }
    String callerUid = resolveUid(call.getCallerId());
    String calleeUid = resolveUid(call.getCalleeId());
    if (!calleeUid.equals(request.getFromUid())) {
      log.warn("语音信令：answer 发送者角色非法, callUid={}, fromUid={}", request.getCallUid(), request.getFromUid());
      return;
    }
    if (call.getStatus() == VoiceCallStatus.RINGING) {
      call.setStatus(VoiceCallStatus.CONNECTED)
          .setConnectedTime(LocalDateTime.now())
          .setUpdatedUserId(call.getCalleeId());
      voiceCallMapper.update(call);
      scheduleConnectedTimeout(call.getUid());
      push(callerUid, new VoiceSignalEvent()
          .setType("answer")
          .setCallUid(call.getUid())
          .setSdp(request.getSdp()));
    } else {
      push(calleeUid, cancelEvent(call.getUid()));
    }
  }

  /**
   * 处理 reject：被叫 → 主叫。RINGING 时原子 0→3 并通知主叫。
   */
  public void handleReject(VoiceSignalRequest request, String authenticatedUid) {
    request.setFromUid(authenticatedUid);
    VoiceCallModel call = loadAndValidateToken(request);
    if (call == null) {
      return;
    }
    String callerUid = resolveUid(call.getCallerId());
    String calleeUid = resolveUid(call.getCalleeId());
    if (!calleeUid.equals(request.getFromUid())) {
      log.warn("语音信令：reject 发送者角色非法, callUid={}, fromUid={}", request.getCallUid(), request.getFromUid());
      return;
    }
    if (call.getStatus() == VoiceCallStatus.RINGING) {
      call.setStatus(VoiceCallStatus.REJECTED)
          .setEndedTime(LocalDateTime.now())
          .setUpdatedUserId(call.getCalleeId());
      voiceCallMapper.update(call);
      persistAndPushCallNotice(call, "rejected");
      push(callerUid, new VoiceSignalEvent().setType("reject").setCallUid(call.getUid()));
    }
  }

  /**
   * 处理 hangup：主叫或被叫。
   * RINGING + 主叫 → 0→5 + 通知被叫 cancel；RINGING + 被叫 → 0→3 + 通知主叫 reject；
   * CONNECTED → 1→2（结算时长/原因）+ 通知对端 hangup；终态 → 忽略。
   */
  public void handleHangup(VoiceSignalRequest request, String authenticatedUid) {
    request.setFromUid(authenticatedUid);
    VoiceCallModel call = loadAndValidateToken(request);
    if (call == null) {
      return;
    }
    String callerUid = resolveUid(call.getCallerId());
    String calleeUid = resolveUid(call.getCalleeId());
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
        voiceCallMapper.update(call);
        persistAndPushCallNotice(call, "cancelled");
        push(calleeUid, cancelEvent(call.getUid()));
      } else {
        call.setStatus(VoiceCallStatus.REJECTED)
            .setEndedTime(LocalDateTime.now())
            .setUpdatedUserId(fromUserId);
        voiceCallMapper.update(call);
        push(callerUid, new VoiceSignalEvent().setType("reject").setCallUid(call.getUid()));
        push(calleeUid, cancelEvent(call.getUid()));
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
      voiceCallMapper.update(call);
      String otherUid = fromCaller ? calleeUid : callerUid;
      push(otherUid, new VoiceSignalEvent()
          .setType("hangup")
          .setCallUid(call.getUid())
          .setNetworkError(request.getNetworkError()));
    }
  }

  /**
   * 通话结束落一条单聊系统通知（voice-call 的 missed/rejected/cancelled）。
   *
   * <p>c_read=UNREAD(0) 使其参与未读数计算（仅对 c_to_id=被叫 计未读，主叫不因自己“发送”计未读）；
   * c_status=NORMAL 使其随历史正常加载、会话时间上浮。落库后向主被叫双方各推同一条消息，
   * 展示文案由发布方在此生成（双端同一行文案）。
   */
  private void persistAndPushCallNotice(VoiceCallModel call, String outcome) {
    UserRepositoryModel caller = userRepository.getUserById(call.getCallerId());
    UserRepositoryModel callee = userRepository.getUserById(call.getCalleeId());
    if (caller == null || callee == null) {
      log.warn("语音通话落通知失败：用户不存在, callUid={}", call.getUid());
      return;
    }

    String text = switch (outcome) {
      case "missed" -> "通话未接听";
      case "rejected" -> "通话已拒绝";
      case "cancelled" -> "通话已取消";
      default -> "通话已结束";
    };
    List<MessageSegment> content = List.of(new NoticeSegment(text));
    MessageRepositoryModel model = new MessageRepositoryModel()
        .setFromId(call.getCallerId())
        .setToId(call.getCalleeId())
        .setContent(content)
        .setThreadId(null)
        .setStatus(MessageStatus.NORMAL.getValue())
        .setRead(MessageReadStatus.UNREAD.getValue())
        .setCreatedUserId(call.getCallerId())
        .setUpdatedUserId(call.getCallerId());
    userMessageRepository.add(model);

    Message message = new Message();
    message.setId(model.getId());
    message.setFrom(MessageUserRef.of(caller));
    message.setTo(MessageUserRef.of(callee));
    message.setContent(content);
    message.setStatus(MessageStatus.NORMAL.getValue());
    message.setRead(MessageReadStatus.UNREAD.getValue());
    message.setTimestamp(System.currentTimeMillis());

    wsMessageSender.sendMessageToUser(caller.getUid(), message);
    wsMessageSender.sendMessageToUser(callee.getUid(), message);
  }

  /**
   * 振铃超时结算：0→4（missed），通知双方。
   * 由 initiate 排定的单次定时器与启动兜底调用；update 的状态守卫保证
   * 已接听/拒绝/取消时 updated=0，晚触发自动空操作。
   */
  public void settleRingingTimeout(String callUid) {
    VoiceCallModel call = voiceCallMapper.getList(new VoiceCallParameter().setUid(callUid))
        .stream().findFirst().orElse(null);
    if (call == null || call.getStatus() != VoiceCallStatus.RINGING) {
      return;
    }
    voiceCallMapper.update(call
        .setStatus(VoiceCallStatus.MISSED)
        .setEndedTime(LocalDateTime.now())
        .setUpdatedUserId(0L));
    persistAndPushCallNotice(call, "missed");
    VoiceSignalEvent missed = new VoiceSignalEvent().setType("missed").setCallUid(callUid);
    push(resolveUid(call.getCallerId()), missed);
    push(resolveUid(call.getCalleeId()), missed);
  }

  /**
   * 接通超时结算：接通超过 15min 且至少一方离线 → 1→2（endReason=1），在线方收 hangup(networkError)。
   * 双方在线则不结算，15 分钟后再次检查（与原轮询语义一致）。
   */
  public void settleConnectedTimeout(String callUid) {
    VoiceCallModel call = voiceCallMapper.getList(new VoiceCallParameter().setUid(callUid))
        .stream().findFirst().orElse(null);
    if (call == null || call.getStatus() != VoiceCallStatus.CONNECTED) {
      return;
    }
    String callerUid = resolveUid(call.getCallerId());
    String calleeUid = resolveUid(call.getCalleeId());
    boolean callerOffline = callerUid == null || !onlineStatusCache.isOnline(callerUid);
    boolean calleeOffline = calleeUid == null || !onlineStatusCache.isOnline(calleeUid);
    if (!callerOffline && !calleeOffline) {
      scheduleConnectedTimeout(callUid);
      return;
    }
    LocalDateTime now = LocalDateTime.now();
    int duration = call.getConnectedTime() != null
        ? (int) Duration.between(call.getConnectedTime(), now).getSeconds()
        : 0;
    voiceCallMapper.update(call
        .setStatus(VoiceCallStatus.ENDED)
        .setEndedTime(now)
        .setDurationSeconds(duration)
        .setEndReason(1)
        .setUpdatedUserId(0L));
    VoiceSignalEvent hangup = new VoiceSignalEvent()
        .setType("hangup")
        .setCallUid(callUid)
        .setNetworkError(true);
    if (callerOffline && !calleeOffline) {
      push(calleeUid, hangup);
    } else if (!callerOffline && calleeOffline) {
      push(callerUid, hangup);
    }
  }

  /**
   * 启动兜底：结算重启期间丢失定时器的残留 RINGING / CONNECTED 记录。
   */
  @EventListener(ApplicationReadyEvent.class)
  public void settleTimeoutsOnStartup() {
    LocalDateTime now = LocalDateTime.now();
    for (VoiceCallModel call : voiceCallMapper.getList(new VoiceCallParameter()
        .setStatusList(List.of(VoiceCallStatus.RINGING))
        .setCreatedBefore(now.minusSeconds(RINGING_TIMEOUT_SECONDS)))) {
      settleRingingTimeout(call.getUid());
    }
    for (VoiceCallModel call : voiceCallMapper.getList(new VoiceCallParameter()
        .setStatusList(List.of(VoiceCallStatus.CONNECTED))
        .setConnectedBefore(now.minusMinutes(CONNECTED_TIMEOUT_MINUTES)))) {
      settleConnectedTimeout(call.getUid());
    }
  }

  private void scheduleConnectedTimeout(String callUid) {
    voiceCallTaskScheduler.schedule(() -> safelySettle("接通超时", () -> settleConnectedTimeout(callUid)),
        Instant.now().plus(Duration.ofMinutes(CONNECTED_TIMEOUT_MINUTES)));
  }

  private void safelySettle(String scene, Runnable task) {
    try {
      task.run();
    } catch (Exception e) {
      log.error("语音通话{}结算异常", scene, e);
    }
  }

  private VoiceCallModel loadAndValidateToken(VoiceSignalRequest request) {
    VoiceCallModel call = voiceCallMapper.getList(new VoiceCallParameter().setUid(request.getCallUid()))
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

  private String resolveUid(Long userId) {
    if (userId == null) {
      return null;
    }
    UserRepositoryModel user = userRepository.getUserById(userId);
    return user != null ? user.getUid() : null;
  }

  private void push(String uid, VoiceSignalEvent event) {
    if (uid == null) {
      return;
    }
    wsMessageSender.sendVoiceToUser(uid, event);
  }

  private VoiceSignalEvent cancelEvent(String callUid) {
    return new VoiceSignalEvent().setType("cancel").setCallUid(callUid);
  }

  private String generateCallToken() {
    byte[] bytes = new byte[32];
    new SecureRandom().nextBytes(bytes);
    return HexFormat.of().formatHex(bytes);
  }
}
