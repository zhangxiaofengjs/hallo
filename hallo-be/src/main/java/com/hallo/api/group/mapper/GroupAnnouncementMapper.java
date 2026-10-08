package com.hallo.api.group.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.hallo.api.group.mapper.model.GroupAnnouncementModel;
import com.hallo.api.group.mapper.model.GroupAnnouncementReadModel;

//TODO 动态参数可以解决的问题不要开放那么多SQL
@Mapper
public interface GroupAnnouncementMapper {
  List<GroupAnnouncementModel> getAnnouncementsByGroupId(@Param("groupId") Long groupId, @Param("userId") Long userId,
      @Param("spaceId") Long spaceId);

  List<GroupAnnouncementModel> getUnreadAnnouncementsByGroupId(@Param("groupId") Long groupId,
      @Param("userId") Long userId, @Param("spaceId") Long spaceId);

  GroupAnnouncementModel getAnnouncementById(@Param("id") Long id, @Param("userId") Long userId,
      @Param("spaceId") Long spaceId);

  int add(GroupAnnouncementModel announcement);

  int updateContent(@Param("id") Long id, @Param("content") String content,
      @Param("updatedUserId") Long updatedUserId, @Param("spaceId") Long spaceId);

  int delete(@Param("id") Long id, @Param("spaceId") Long spaceId);

  int deleteReadByAnnouncementId(@Param("announcementId") Long announcementId, @Param("spaceId") Long spaceId);

  int deleteReadByUserInGroup(@Param("groupId") Long groupId, @Param("userId") Long userId,
      @Param("spaceId") Long spaceId);

  int togglePin(@Param("id") Long id, @Param("spaceId") Long spaceId);

  int addRead(@Param("announcementId") Long announcementId, @Param("userId") Long userId,
      @Param("spaceId") Long spaceId);

  int hasRead(@Param("announcementId") Long announcementId, @Param("userId") Long userId,
      @Param("spaceId") Long spaceId);

  int addReadBatch(@Param("groupId") Long groupId, @Param("userId") Long userId,
      @Param("spaceId") Long spaceId);

  int addReadBatchForOwnAnnouncements(@Param("groupId") Long groupId, @Param("userId") Long userId,
      @Param("spaceId") Long spaceId);

  List<GroupAnnouncementReadModel> getReadStatusByAnnouncementId(@Param("groupId") Long groupId,
      @Param("announcementId") Long announcementId, @Param("spaceId") Long spaceId);
}
