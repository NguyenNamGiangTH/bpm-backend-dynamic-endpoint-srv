package com.th.dynamic.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class TableColumnsWithoutSaveRequest extends TestConnectionRequest {

    private String tableName;

    // Constructor
    public TableColumnsWithoutSaveRequest() {
        super();
    }
}
