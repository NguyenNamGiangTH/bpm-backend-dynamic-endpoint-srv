package com.th.dynamic.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "dynamic-endpoint")
public class DynamicEndpointProperties {

    private AutoDeployment autoDeployment = new AutoDeployment();
    private Startup startup = new Startup();

    @Data
    public static class AutoDeployment {
        private boolean enabled = true;
        private int delaySeconds = 3;
        private int batchDelayMs = 200;
    }

    @Data
    public static class Startup {
        private boolean skipRedisSync = false;
        private boolean fallbackToDatabase = true;
    }
}