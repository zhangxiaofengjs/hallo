package com.hallo.api.group.dto.request;

import java.util.List;

import lombok.Data;

@Data
public class SetGroupAdminsRequest {
    private List<String> userUids;
}
