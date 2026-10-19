package com.hallo.api.schedule.repository;

import java.util.List;

import org.springframework.stereotype.Repository;

import com.hallo.api.schedule.mapper.UserScheduledTaskMapper;
import com.hallo.api.schedule.mapper.model.UserScheduledTaskModel;
import com.hallo.api.schedule.mapper.parameter.UserScheduledTaskParam;
import com.hallo.fw.context.SpaceContext;

import lombok.RequiredArgsConstructor;

/**
 * 用户定时任务仓储
 *
 * @author zhangxiaofeng
 * @create 2026年10月16日
 */
@Repository
@RequiredArgsConstructor
public class UserScheduledTaskRepository {
  private final UserScheduledTaskMapper userScheduledTaskMapper;

  /**
   * 查询任务。
   */
  public List<UserScheduledTaskModel> getList(UserScheduledTaskParam param) {
    return userScheduledTaskMapper.getList(param);
  }

  public void add(UserScheduledTaskModel model) {
    model.setSpaceId(SpaceContext.requireSpaceId());
    userScheduledTaskMapper.add(model);
  }

  public int update(UserScheduledTaskModel model) {
    model.setSpaceId(SpaceContext.requireSpaceId());
    return userScheduledTaskMapper.update(model);
  }

  public int delete(Long id) {
    return userScheduledTaskMapper.delete(id, SpaceContext.requireSpaceId());
  }
}
