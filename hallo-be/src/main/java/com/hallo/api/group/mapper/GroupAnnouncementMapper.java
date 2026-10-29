package com.hallo.api.group.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.hallo.api.group.mapper.model.GroupAnnouncementModel;
import com.hallo.api.group.mapper.model.GroupAnnouncementReadModel;
import com.hallo.api.group.mapper.parameter.GroupAnnouncementQueryParam;
import com.hallo.api.group.mapper.parameter.GroupAnnouncementReadParam;

@Mapper
public interface GroupAnnouncementMapper {
  // 群公告主体
  List<GroupAnnouncementModel> getAnnouncements(GroupAnnouncementQueryParam param);

  int add(GroupAnnouncementModel announcement);

  int updateContent(@Param("id") Long id, @Param("content") String content,
      @Param("updatedUserId") Long updatedUserId, @Param("spaceId") Long spaceId);

  int delete(@Param("id") Long id, @Param("spaceId") Long spaceId);

  int togglePin(@Param("id") Long id, @Param("spaceId") Long spaceId);

  // 群公告已读记录
  int deleteReadByAnnouncementId(@Param("announcementId") Long announcementId, @Param("spaceId") Long spaceId);

  int deleteReadByUserInGroup(@Param("groupId") Long groupId, @Param("userId") Long userId,
      @Param("spaceId") Long spaceId);

  int addRead(GroupAnnouncementReadParam param);

  List<GroupAnnouncementReadModel> getReadStatusByAnnouncementId(@Param("groupId") Long groupId,
      @Param("announcementId") Long announcementId, @Param("spaceId") Long spaceId);
}
