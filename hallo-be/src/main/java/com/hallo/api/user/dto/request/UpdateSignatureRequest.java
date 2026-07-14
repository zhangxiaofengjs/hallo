package com.hallo.api.user.dto.request;

import lombok.Data;

@Data
public class UpdateSignatureRequest {
  private String personalSignature;
  private String personalStatus;
}