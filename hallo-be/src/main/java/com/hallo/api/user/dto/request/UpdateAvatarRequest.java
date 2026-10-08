package com.hallo.api.user.dto.request;

import org.springframework.web.multipart.MultipartFile;

import lombok.Data;

@Data
public class UpdateAvatarRequest {
  private String avatar;
  private MultipartFile file;
}
