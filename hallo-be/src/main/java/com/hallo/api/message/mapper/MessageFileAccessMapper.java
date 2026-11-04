package com.hallo.api.message.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface MessageFileAccessMapper {
  boolean existsAccessibleFile(@Param("fileUid") String fileUid,
      @Param("userId") Long userId,
      @Param("spaceId") Long spaceId);
}
