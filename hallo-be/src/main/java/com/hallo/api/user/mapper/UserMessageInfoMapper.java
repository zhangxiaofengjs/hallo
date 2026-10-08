package com.hallo.api.user.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.hallo.api.user.dto.UserMessageInfo;

/**
 * 用户消息统计查询
 */
@Mapper
public interface UserMessageInfoMapper {
  List<UserMessageInfo> getUserMessageInfoList(@Param("userId") Long userId,
      @Param("contactIds") List<Long> contactIds, @Param("spaceId") Long spaceId);
}
