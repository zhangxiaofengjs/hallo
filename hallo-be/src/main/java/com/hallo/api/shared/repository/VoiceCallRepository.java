package com.hallo.api.shared.repository;

import java.util.List;

import org.springframework.stereotype.Repository;

import com.hallo.api.shared.mapper.VoiceCallRepositoryMapper;
import com.hallo.api.shared.mapper.model.VoiceCallRepositoryModel;
import com.hallo.api.shared.mapper.parameter.VoiceCallRepositoryParam;
import com.hallo.fw.context.SpaceContext;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class VoiceCallRepository {
  private final VoiceCallRepositoryMapper voiceCallRepositoryMapper;

  public void add(VoiceCallRepositoryModel model) {
    model.setSpaceId(SpaceContext.requireSpaceId());
    voiceCallRepositoryMapper.add(model);
  }

  public List<VoiceCallRepositoryModel> getList(VoiceCallRepositoryParam param) {
    param.setSpaceId(SpaceContext.requireSpaceId());
    return voiceCallRepositoryMapper.getList(param);
  }

  public int update(VoiceCallRepositoryModel model) {
    model.setSpaceId(SpaceContext.requireSpaceId());
    return voiceCallRepositoryMapper.update(model);
  }
}
