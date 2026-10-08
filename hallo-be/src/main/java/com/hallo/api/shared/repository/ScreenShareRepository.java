package com.hallo.api.shared.repository;

import java.util.List;

import org.springframework.stereotype.Repository;

import com.hallo.api.shared.mapper.ScreenShareRepositoryMapper;
import com.hallo.api.shared.mapper.model.ScreenShareRepositoryModel;
import com.hallo.api.shared.mapper.parameter.ScreenShareRepositoryParam;
import com.hallo.fw.context.SpaceContext;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class ScreenShareRepository {
  private final ScreenShareRepositoryMapper screenShareRepositoryMapper;

  public void add(ScreenShareRepositoryModel model) {
    model.setSpaceId(SpaceContext.requireSpaceId());
    screenShareRepositoryMapper.add(model);
  }

  public List<ScreenShareRepositoryModel> getList(ScreenShareRepositoryParam param) {
    param.setSpaceId(SpaceContext.requireSpaceId());
    return screenShareRepositoryMapper.getList(param);
  }

  public int update(ScreenShareRepositoryModel model) {
    model.setSpaceId(SpaceContext.requireSpaceId());
    return screenShareRepositoryMapper.update(model);
  }
}
