package com.th.dynamic.dto;

import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ParameterDefinition {
    private String name;
    private String type;
    private Boolean required = false;
    private String defaultValue;
    private String description;
    private String validation;
}