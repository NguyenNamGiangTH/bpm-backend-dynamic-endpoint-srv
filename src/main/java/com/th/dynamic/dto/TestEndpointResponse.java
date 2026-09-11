package com.th.dynamic.dto;

import lombok.*;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TestEndpointResponse {
    private Boolean success;
    private Object data;
    private String message;
    private Integer statusCode;
    private Long responseTimeMs;
    private LocalDateTime testedAt;
}