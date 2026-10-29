package com.hallo.api.group.mapper.parameter;

import lombok.Data;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
public class GroupAnnouncementReadParam {
  private Long groupId;
  private Long announcementId;
  private Long userId;
  private Long spaceId;

  public static GroupAnnouncementReadParam of(Long groupId, Long announcementId, Long userId,
      Long spaceId) {
    return new GroupAnnouncementReadParam()
        .setGroupId(groupId)
        .setAnnouncementId(announcementId)
        .setUserId(userId)
        .setSpaceId(spaceId);
  }
}
