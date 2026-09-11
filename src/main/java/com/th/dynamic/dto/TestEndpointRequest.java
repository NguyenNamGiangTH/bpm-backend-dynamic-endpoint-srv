package com.th.dynamic.dto;

import lombok.*;

import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TestEndpointRequest {
    private Map<String, String> queryParameters;
    private Map<String, String> pathParameters;
    private Map<String, String> headers;
    private Object requestBody;
}