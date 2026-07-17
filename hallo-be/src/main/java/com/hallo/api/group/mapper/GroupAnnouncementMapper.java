package com.hallo.api.group.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.hallo.api.group.mapper.model.GroupAnnouncementModel;
import com.hallo.api.group.mapper.model.GroupAnnouncementReadModel;

@Mapper
public interface GroupAnnouncementMapper {
  List<GroupAnnouncementModel> getAnnouncementsByGroupId(@Param("groupId") Integer groupId, @Param("userId") Integer userId);

  List<GroupAnnouncementModel> getUnreadAnnouncementsByGroupId(@Param("groupId") Integer groupId, @Param("userId") Integer userId, @Param("limit") Integer limit);

  GroupAnnouncementModel getAnnouncementById(@Param("id") Integer id, @Param("userId") Integer userId);

  int add(GroupAnnouncementModel announcement);

  int updateContent(@Param("id") Integer id, @Param("content") String content, @Param("updatedUserId") Integer updatedUserId);

  int delete(@Param("id") Integer id);

  int deleteReadByAnnouncementId(@Param("announcementId") Integer announcementId);

  int deleteReadByUserInGroup(@Param("groupId") Integer groupId, @Param("userId") Integer userId);

  int togglePin(@Param("id") Integer id);

  int addRead(@Param("announcementId") Integer announcementId, @Param("userId") Integer userId);

  int hasRead(@Param("announcementId") Integer announcementId, @Param("userId") Integer userId);

  int addReadBatch(@Param("groupId") Integer groupId, @Param("userId") Integer userId);

  int addReadBatchForOwnAnnouncements(@Param("groupId") Integer groupId, @Param("userId") Integer userId);

  List<GroupAnnouncementReadModel> getReadStatusByAnnouncementId(@Param("groupId") Integer groupId, @Param("announcementId") Integer announcementId);
}
