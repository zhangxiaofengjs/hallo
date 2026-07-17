package com.hallo.api.user.dto.request;

import java.util.List;
import lombok.Data;

@Data
public class AddFriendRequest {
  private List<String> userUids;
}
