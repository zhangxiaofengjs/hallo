package com.hallo.api.group.dto.request;

import java.util.List;

import lombok.Data;

@Data
public class AddUsersToGroupRequest {
    private String groupUid;
    private List<String> userUids;
}
