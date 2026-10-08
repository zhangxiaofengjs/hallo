package com.hallo.api.user.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.hallo.api.user.dto.GroupMessageInfo;

/**
 * 群组消息统计查询
 */
@Mapper
public interface GroupMessageInfoMapper {
  List<GroupMessageInfo> getGroupMessageInfoList(@Param("userId") Long userId,
      @Param("groupIds") List<Long> groupIds,
      @Param("userUid") String userUid,
      @Param("spaceId") Long spaceId);
}
