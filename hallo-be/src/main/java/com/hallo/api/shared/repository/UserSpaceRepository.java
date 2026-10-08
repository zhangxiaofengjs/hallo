package com.hallo.api.shared.repository;

import java.util.List;

import org.springframework.stereotype.Repository;

import com.hallo.api.shared.mapper.UserSpaceRepositoryMapper;
import com.hallo.api.shared.mapper.model.UserSpaceRepositoryModel;
import com.hallo.api.shared.mapper.parameter.UserSpaceRepositoryParam;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class UserSpaceRepository {
  private final UserSpaceRepositoryMapper userSpaceRepositoryMapper;

  public List<UserSpaceRepositoryModel> getList(UserSpaceRepositoryParam param) {
    return userSpaceRepositoryMapper.getList(param);
  }

  public void insert(UserSpaceRepositoryModel membership) {
    userSpaceRepositoryMapper.insert(membership);
  }

  public void update(UserSpaceRepositoryModel membership) {
    userSpaceRepositoryMapper.update(membership);
  }

  public void delete(Long userId, Long spaceId) {
    userSpaceRepositoryMapper.delete(userId, spaceId);
  }

  public boolean hasMember(Long userId, Long spaceId) {
    if (userId == null || spaceId == null) {
      return false;
    }
    UserSpaceRepositoryParam param = new UserSpaceRepositoryParam();
    param.setUserId(userId);
    param.setSpaceId(spaceId);
    return !userSpaceRepositoryMapper.getList(param).isEmpty();
  }
}
