package com.hallo.api.startup;

import java.time.LocalDateTime;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.hallo.api.group.settle.GroupCheckinSettler;
import com.hallo.api.screenshare.settle.ScreenShareSettler;
import com.hallo.api.shared.mapper.model.SpaceRepositoryModel;
import com.hallo.api.shared.mapper.parameter.SpaceRepositoryParam;
import com.hallo.api.shared.repository.SpaceRepository;
import com.hallo.api.voicecall.settle.VoiceCallSettler;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.context.SpaceScope;

import lombok.RequiredArgsConstructor;

/**
 * 启动兜底统一入口：应用就绪后结算重启期间丢失定时器的残留记录（屏幕分享 / 语音通话 / 群签到）。
 * 无请求上下文，故逐空间回放 SpaceContext 后调用各 settler 结算当前空间。
 */
@Component
@RequiredArgsConstructor
public class StartupSettleRunner {
  private final ScreenShareSettler screenShareSettler;
  private final VoiceCallSettler voiceCallSettler;
  private final GroupCheckinSettler checkinSettler;
  private final SpaceRepository spaceRepository;

  @EventListener(ApplicationReadyEvent.class)
  public void settleTimeoutsOnStartup() {
    LocalDateTime now = LocalDateTime.now();
    for (SpaceRepositoryModel space : spaceRepository.getList(new SpaceRepositoryParam())) {
      SpaceContext.runWith(new SpaceScope(space.getId(), space.getUid()), () -> {
        screenShareSettler.settleTimeoutsForCurrentSpace(now);
        voiceCallSettler.settleTimeoutsForCurrentSpace(now);
        checkinSettler.settleCheckinsForCurrentSpace(now);
      });
    }
  }
}
