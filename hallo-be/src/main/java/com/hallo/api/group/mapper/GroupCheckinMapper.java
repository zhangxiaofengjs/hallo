package com.hallo.api.group.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.hallo.api.group.mapper.model.GroupCheckinModel;
import com.hallo.api.group.mapper.model.GroupCheckinRecordModel;
import com.hallo.api.group.mapper.parameter.GroupCheckinParameter;

@Mapper
public interface GroupCheckinMapper {

  /** 查询签到 */
  List<GroupCheckinModel> getCheckins(GroupCheckinParameter param);

  /** 添加签到 */
  int add(GroupCheckinModel checkin);

  /** 更新签到状态 */
  int updateStatus(@Param("id") Long id, @Param("status") Integer status,
      @Param("updatedUserId") Long updatedUserId, @Param("spaceId") Long spaceId);

  /** 添加签到记录 */
  int addRecord(@Param("checkinId") Long checkinId, @Param("userId") Long userId,
      @Param("spaceId") Long spaceId);

  /** 查询群成员签到情况（含未签到成员，checkinTime 为 null 即未签） */
  List<GroupCheckinRecordModel> getUsersByCheckinId(@Param("groupId") Long groupId,
      @Param("checkinId") Long checkinId, @Param("spaceId") Long spaceId);
}
