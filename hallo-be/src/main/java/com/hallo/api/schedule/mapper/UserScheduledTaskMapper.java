package com.hallo.api.schedule.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.hallo.api.schedule.mapper.model.UserScheduledTaskModel;
import com.hallo.api.schedule.mapper.parameter.UserScheduledTaskParam;

/**
 * 用户定时任务 Mapper
 *
 * @author zhangxiaofeng
 * @create 2026年10月16日
 */
@Mapper
public interface UserScheduledTaskMapper {
  /** 动态条件查询用户定时任务 */
  List<UserScheduledTaskModel> getList(UserScheduledTaskParam param);

  /** 插入用户定时任务，回填自增主键 */
  int add(UserScheduledTaskModel model);

  /** 按 id 更新用户定时任务（限定本空间） */
  int update(UserScheduledTaskModel model);

  /** 按 id 删除用户定时任务（限定本空间） */
  int delete(@Param("id") Long id, @Param("spaceId") Long spaceId);
}
