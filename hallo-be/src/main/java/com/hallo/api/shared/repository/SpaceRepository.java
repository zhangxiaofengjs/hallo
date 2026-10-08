package com.hallo.api.shared.repository;

import java.util.List;

import org.springframework.stereotype.Repository;

import com.hallo.api.shared.mapper.SpaceRepositoryMapper;
import com.hallo.api.shared.mapper.model.SpaceRepositoryModel;
import com.hallo.api.shared.mapper.parameter.SpaceRepositoryParam;
import com.hallo.fw.exception.BizException;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class SpaceRepository {
  private final SpaceRepositoryMapper spaceRepositoryMapper;

  public List<SpaceRepositoryModel> getList(SpaceRepositoryParam param) {
    return spaceRepositoryMapper.getList(param);
  }

  public SpaceRepositoryModel getSpace(String uid) {
    return getList(new SpaceRepositoryParam().setUid(uid)).stream().findFirst().orElse(null);
  }

  public SpaceRepositoryModel getSpace(Long id) {
    return getList(new SpaceRepositoryParam().setId(id)).stream().findFirst().orElse(null);
  }

  public Long requireSpaceId(String spaceUid) {
    SpaceRepositoryModel space = getSpace(spaceUid);
    if (space == null || space.getId() == null) {
      return BizException.throwException("空间不存在:{}", spaceUid);
    }
    return space.getId();
  }

  public Long insert(SpaceRepositoryModel space) {
    spaceRepositoryMapper.insert(space);
    return space.getId();
  }

  public void update(SpaceRepositoryModel space) {
    spaceRepositoryMapper.update(space);
  }
}
