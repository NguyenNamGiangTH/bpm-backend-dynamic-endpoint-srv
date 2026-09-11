package com.th.dynamic.dto;

import lombok.*;

import java.time.LocalDateTime;
import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TestConnectionResponse {
    private Boolean success;
    private String message;
    private Long responseTimeMs;
    private LocalDateTime testedAt;
    private Map<String, Object> metadata;
}