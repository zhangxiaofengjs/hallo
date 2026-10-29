package com.hallo.api.group.mapper.parameter;

import lombok.Data;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
public class GroupAnnouncementQueryParam {
  private Long groupId;
  private Long announcementId;
  private Long userId;
  private Long spaceId;
  private boolean unreadOnly;

  public static GroupAnnouncementQueryParam ofGroup(Long groupId, Long userId, Long spaceId,
      boolean unreadOnly) {
    return new GroupAnnouncementQueryParam()
        .setGroupId(groupId)
        .setUserId(userId)
        .setSpaceId(spaceId)
        .setUnreadOnly(unreadOnly);
  }

  public static GroupAnnouncementQueryParam ofAnnouncement(Long groupId, Long announcementId,
      Long userId, Long spaceId) {
    return ofGroup(groupId, userId, spaceId, false).setAnnouncementId(announcementId);
  }
}
