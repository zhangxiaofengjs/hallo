package com.hallo.api.voicecall.settle;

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
import com.hallo.api.common.enums.VoiceCallStatus;
import com.hallo.api.common.vo.MessageSegment;
import com.hallo.api.common.vo.NoticeSegment;
import com.hallo.api.components.ws.WsMessageSender;
import com.hallo.api.shared.mapper.model.MessageRepositoryModel;
import com.hallo.api.shared.mapper.model.VoiceCallRepositoryModel;
import com.hallo.api.shared.mapper.parameter.VoiceCallRepositoryParam;
import com.hallo.api.shared.repository.UserMessageRepository;
import com.hallo.api.shared.repository.VoiceCallRepository;
import com.hallo.api.voicecall.dto.VoiceSignalEvent;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.context.SpaceScope;
import com.hallo.fw.context.UserCache;

import lombok.RequiredArgsConstructor;

/**
 * 语音通话超时结算：状态落库 + 通知推送。供 service 的定时任务与启动兜底共用（非 service 组件）。
 *
 * @author zhangxiaofeng
 */
@Component
@RequiredArgsConstructor
public class VoiceCallSettler {
  private static final Logger log = LoggerFactory.getLogger(VoiceCallSettler.class);
  private static final int RINGING_TIMEOUT_SECONDS = 180;
  private static final int CONNECTED_TIMEOUT_MINUTES = 15;

  private final VoiceCallRepository voiceCallRepository;
  private final UserCache userCache;
  private final TaskScheduler voiceCallTaskScheduler;
  private final WsMessageSender wsMessageSender;
  private final UserMessageRepository userMessageRepository;

  public void scheduleRingingTimeout(String callUid) {
    SpaceScope scope = SpaceContext.current();
    voiceCallTaskScheduler.schedule(
        () -> SpaceContext.runWith(scope, () -> safelySettle("振铃超时", () -> settleRingingTimeout(callUid))),
        Instant.now().plusSeconds(RINGING_TIMEOUT_SECONDS));
  }

  public void scheduleConnectedTimeout(String callUid) {
    SpaceScope scope = SpaceContext.current();
    voiceCallTaskScheduler.schedule(
        () -> SpaceContext.runWith(scope, () -> safelySettle("接通超时", () -> settleConnectedTimeout(callUid))),
        Instant.now().plus(Duration.ofMinutes(CONNECTED_TIMEOUT_MINUTES)));
  }

  /**
   * 结算当前空间内重启期间丢失定时器的残留 RINGING / CONNECTED 记录。
   * 由 StartupSettleRunner 逐空间回放 SpaceContext 后调用。
   */
  public void settleTimeoutsForCurrentSpace(LocalDateTime now) {
    for (VoiceCallRepositoryModel call : voiceCallRepository.getList(new VoiceCallRepositoryParam()
        .setStatusList(List.of(VoiceCallStatus.RINGING))
        .setCreatedBefore(now.minusSeconds(RINGING_TIMEOUT_SECONDS)))) {
      settleRingingTimeout(call.getUid());
    }
    for (VoiceCallRepositoryModel call : voiceCallRepository.getList(new VoiceCallRepositoryParam()
        .setStatusList(List.of(VoiceCallStatus.CONNECTED))
        .setConnectedBefore(now.minusMinutes(CONNECTED_TIMEOUT_MINUTES)))) {
      settleConnectedTimeout(call.getUid());
    }
  }

  /**
   * 振铃超时结算：0→4（missed），通知双方。
   * update 的状态守卫保证已接听/拒绝/取消时 updated=0，晚触发自动空操作。
   */
  public void settleRingingTimeout(String callUid) {
    VoiceCallRepositoryModel call = voiceCallRepository.getList(new VoiceCallRepositoryParam()
        .setUid(callUid))
        .stream().findFirst().orElse(null);
    if (call == null || call.getStatus() != VoiceCallStatus.RINGING) {
      return;
    }
    voiceCallRepository.update(call
        .setStatus(VoiceCallStatus.MISSED)
        .setEndedTime(LocalDateTime.now())
        .setUpdatedUserId(0L));
    persistAndPushCallNotice(call, "missed");
    VoiceSignalEvent missed = new VoiceSignalEvent().setType("missed").setCallUid(callUid);
    User caller = userCache.getUser(call.getCallerId());
    wsMessageSender.sendVoiceEvent(caller != null ? caller.getUid() : null, missed);
    User callee = userCache.getUser(call.getCalleeId());
    wsMessageSender.sendVoiceEvent(callee != null ? callee.getUid() : null, missed);
  }

  /**
   * 接通超时结算：接通超过 15min 且至少一方离线 → 1→2（endReason=1），在线方收 hangup(networkError)。
   * 双方在线则不结算，15 分钟后再次检查（与原轮询语义一致）。
   */
  public void settleConnectedTimeout(String callUid) {
    VoiceCallRepositoryModel call = voiceCallRepository.getList(new VoiceCallRepositoryParam()
        .setUid(callUid))
        .stream().findFirst().orElse(null);
    if (call == null || call.getStatus() != VoiceCallStatus.CONNECTED) {
      return;
    }
    User caller = userCache.getUser(call.getCallerId());
    String callerUid = caller != null ? caller.getUid() : null;
    User callee = userCache.getUser(call.getCalleeId());
    String calleeUid = callee != null ? callee.getUid() : null;
    boolean callerOffline = callerUid == null || !userCache.isOnline(callerUid);
    boolean calleeOffline = calleeUid == null || !userCache.isOnline(calleeUid);
    if (!callerOffline && !calleeOffline) {
      scheduleConnectedTimeout(callUid);
      return;
    }
    LocalDateTime now = LocalDateTime.now();
    int duration = call.getConnectedTime() != null
        ? (int) Duration.between(call.getConnectedTime(), now).getSeconds()
        : 0;
    voiceCallRepository.update(call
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
      wsMessageSender.sendVoiceEvent(calleeUid, hangup);
    } else if (!callerOffline && calleeOffline) {
      wsMessageSender.sendVoiceEvent(callerUid, hangup);
    }
  }

  private void safelySettle(String scene, Runnable task) {
    try {
      task.run();
    } catch (Exception e) {
      log.error("语音通话{}结算异常", scene, e);
    }
  }

  /**
   * 通话结束落一条单聊系统通知（voice-call 的 missed/rejected/cancelled）。
   */
  public void persistAndPushCallNotice(VoiceCallRepositoryModel call, String outcome) {
    User caller = userCache.getUser(call.getCallerId());
    User callee = userCache.getUser(call.getCalleeId());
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

    wsMessageSender.sendMessageEvent(caller.getUid(), message);
    wsMessageSender.sendMessageEvent(callee.getUid(), message);
  }
}
