package com.hallo.api.group.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.hallo.api.group.mapper.model.GroupAnnouncementModel;
import com.hallo.api.group.mapper.model.GroupAnnouncementReadModel;

@Mapper
public interface GroupAnnouncementMapper {
  List<GroupAnnouncementModel> getAnnouncementsByGroupId(@Param("groupId") Long groupId, @Param("userId") Long userId);

  List<GroupAnnouncementModel> getUnreadAnnouncementsByGroupId(@Param("groupId") Long groupId,
      @Param("userId") Long userId);

  GroupAnnouncementModel getAnnouncementById(@Param("id") Long id, @Param("userId") Long userId);

  int add(GroupAnnouncementModel announcement);

  int updateContent(@Param("id") Long id, @Param("content") String content,
      @Param("updatedUserId") Long updatedUserId);

  int delete(@Param("id") Long id);

  int deleteReadByAnnouncementId(@Param("announcementId") Long announcementId);

  int deleteReadByUserInGroup(@Param("groupId") Long groupId, @Param("userId") Long userId);

  int togglePin(@Param("id") Long id);

  int addRead(@Param("announcementId") Long announcementId, @Param("userId") Long userId);

  int hasRead(@Param("announcementId") Long announcementId, @Param("userId") Long userId);

  int addReadBatch(@Param("groupId") Long groupId, @Param("userId") Long userId);

  int addReadBatchForOwnAnnouncements(@Param("groupId") Long groupId, @Param("userId") Long userId);

  List<GroupAnnouncementReadModel> getReadStatusByAnnouncementId(@Param("groupId") Long groupId,
      @Param("announcementId") Long announcementId);
}
