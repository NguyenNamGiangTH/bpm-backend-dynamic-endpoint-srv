package com.th.dynamic.processor;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.camel.Exchange;
import org.apache.camel.Processor;
import org.springframework.stereotype.Component;

import javax.script.ScriptEngine;
import javax.script.ScriptEngineManager;
import javax.script.ScriptException;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * ScriptableProcessor - Using standalone ExchangeHelper for GraalVM compatibility
 * Solution: Use standalone class instead of inner class for better JS engine compatibility
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ScriptableProcessor implements Processor {

    private final ObjectMapper objectMapper;
    private final ScriptEngineManager scriptEngineManager = new ScriptEngineManager();

    @Override
    public void process(Exchange exchange) throws Exception {
        // This is a base processor - specific implementations will be created dynamically
    }

    /**
     * Execute JavaScript preProcessor
     */
    public void executePreProcessor(String preProcessorScript, Exchange exchange) throws Exception {
        if (preProcessorScript == null || preProcessorScript.trim().isEmpty()) {
            log.debug("No preProcessor script provided, skipping");
            return;
        }

        log.debug("Executing preProcessor script");

        try {
            ScriptEngine engine = getJavaScriptEngine();

            // Setup context with standalone ExchangeHelper
            LoggingCollector loggingCollector = setupPreProcessorContext(engine, exchange);

            // Execute script
            engine.eval(preProcessorScript);

            // Flush logs after execution
            loggingCollector.flushLogs();

            log.debug("PreProcessor script executed successfully");

        } catch (ScriptException e) {
            log.error("PreProcessor script execution failed: {}", e.getMessage());
            log.error("Script error details: ", e);
            throw new RuntimeException("PreProcessor execution failed: " + e.getMessage(), e);
        }
    }

    /**
     * Execute JavaScript postProcessor
     */
    public void executePostProcessor(String postProcessorScript, Exchange exchange) throws Exception {
        if (postProcessorScript == null || postProcessorScript.trim().isEmpty()) {
            log.debug("No postProcessor script provided, skipping");
            return;
        }

        log.debug("Executing postProcessor script");

        try {
            ScriptEngine engine = getJavaScriptEngine();
            LoggingCollector loggingCollector = setupPostProcessorContext(engine, exchange);
            engine.eval(postProcessorScript);
            loggingCollector.flushLogs();
            log.debug("PostProcessor script executed successfully");

        } catch (ScriptException e) {
            log.error("PostProcessor script execution failed: {}", e.getMessage());
            throw new RuntimeException("PostProcessor execution failed: " + e.getMessage(), e);
        }
    }

    /**
     * Get JavaScript engine with proper priority
     */
    private ScriptEngine getJavaScriptEngine() {
        ScriptEngine engine = null;

        // Try engines in order of preference
        String[] engineNames = {"nashorn", "javascript", "graal.js", "rhino"};

        for (String engineName : engineNames) {
            try {
                engine = scriptEngineManager.getEngineByName(engineName);
                if (engine != null) {
                    log.debug("Using {} JavaScript engine", engineName);
                    return engine;
                }
            } catch (Exception e) {
                log.debug("{} engine not available: {}", engineName, e.getMessage());
            }
        }

        if (engine == null) {
            throw new RuntimeException("No JavaScript engine available. Please ensure nashorn-core or graalvm-js is in classpath");
        }

        return engine;
    }

    /**
     * LoggingCollector - Collect logs from JavaScript and flush to Java logging
     */
    public static class LoggingCollector {
        private final List<String> logs = new ArrayList<>();
        private final List<String> errors = new ArrayList<>();

        public void jsLog(String message) {
            logs.add("[JS] " + message);
        }

        public void jsError(String message) {
            errors.add("[JS ERROR] " + message);
        }

        public void jsDebug(String message) {
            logs.add("[JS DEBUG] " + message);
        }

        public void flushLogs() {
            // Output collected logs using proper logging
            for (String logMsg : logs) {
                log.info(logMsg);
            }
            for (String error : errors) {
                log.error(error);
            }

            // Clear collections
            logs.clear();
            errors.clear();
        }
    }

    /**
     * Simple Console Bridge - NO interfaces, pure Java methods
     */
    public static class ConsoleBridge {
        private final LoggingCollector logger;

        public ConsoleBridge(LoggingCollector logger) {
            this.logger = logger;
        }

        // Simple public methods that all JS engines can call
        public void log(String message) {
            logger.jsLog(String.valueOf(message));
        }

        public void error(String message) {
            logger.jsError(String.valueOf(message));
        }

        public void debug(String message) {
            logger.jsDebug(String.valueOf(message));
        }
    }

    /**
     * Setup context for PreProcessor with standalone ExchangeHelper
     */
    private LoggingCollector setupPreProcessorContext(ScriptEngine engine, Exchange exchange) throws Exception {
        log.debug("Starting PreProcessor context setup...");

        // 1. Extract và setup query parameters
        Map<String, String> javaQueryParams = extractQueryParameters(exchange);
        String queryParamsJson = objectMapper.writeValueAsString(javaQueryParams);
        engine.eval("var queryParams = " + queryParamsJson + ";");
        log.debug(" queryParams setup completed: {}", queryParamsJson);

        // 2. Setup headers
        Map<String, Object> javaHeaders = exchange.getIn().getHeaders();
        Map<String, String> safeHeaders = new HashMap<>();
        javaHeaders.forEach((k, v) -> {
            if (v != null) {
                safeHeaders.put(k, v.toString());
            }
        });
        String headersJson = objectMapper.writeValueAsString(safeHeaders);
        engine.eval("var headers = " + headersJson + ";");
        log.debug(" headers setup completed");

        // 3. Setup body
        Object body = exchange.getIn().getBody();
        if (body != null) {
            if (body instanceof String) {
                engine.put("bodyString", body);
                engine.eval("var body = bodyString;");
            } else {
                String bodyJson = objectMapper.writeValueAsString(body);
                engine.eval("var body = " + bodyJson + ";");
            }
        } else {
            engine.eval("var body = null;");
        }
        log.debug(" body setup completed");

        // 4. 🔥 IMPORTANT: Create standalone ExchangeHelper instance
        ExchangeHelper helper = new ExchangeHelper(exchange);
        engine.put("exchangeHelper", helper);
        log.debug(" ExchangeHelper (standalone) setup completed");

        // 5. Create logging collector and simple console bridge
        LoggingCollector loggingCollector = new LoggingCollector();
        ConsoleBridge consoleBridge = new ConsoleBridge(loggingCollector);
        engine.put("consoleBridge", consoleBridge);

        // 6. Setup utility functions
        String utilityFunctions = """
            // Console functions using simple Java methods
            var console = {
              log: function(message) {
                consoleBridge.log(String(message));
              },
              error: function(message) {
                consoleBridge.error(String(message));
              },
              debug: function(message) {
                consoleBridge.debug(String(message));
              }
            };
            
            // Utility functions using standalone ExchangeHelper
            function setProperty(key, value) {
              try {
                // Convert value to JSON string for consistent handling
                var jsonValue = JSON.stringify(value);
                exchangeHelper.setPropertyFromJS(String(key), jsonValue);
                console.debug("Property set: " + key);
              } catch(e) {
                console.error("Error in setProperty: " + e);
                // Fallback to direct set
                try {
                  exchangeHelper.setPropertyDirect(String(key), value);
                } catch(e2) {
                  console.error("Fallback also failed: " + e2);
                }
              }
            }
            
            function getProperty(key) {
              try {
                var result = exchangeHelper.getPropertyAsString(String(key));
                return result ? JSON.parse(result) : null;
              } catch(e) {
                console.error("Error in getProperty: " + e);
                // Try direct get as fallback
                return exchangeHelper.getProperty(String(key));
              }
            }
            
            function setHeader(key, value) {
              try {
                exchangeHelper.setHeader(String(key), String(value));
                console.debug("Header set: " + key);
              } catch(e) {
                console.error("Error in setHeader: " + e);
              }
            }
            
            function getHeader(key) {
              try {
                return exchangeHelper.getHeader(String(key));
              } catch(e) {
                console.error("Error in getHeader: " + e);
                return null;
              }
            }
            
            function setBody(value) {
              try {
                var jsonValue = JSON.stringify(value);
                exchangeHelper.setBodyFromJS(jsonValue);
                console.debug("Body set");
              } catch(e) {
                console.error("Error in setBody: " + e);
                try {
                  exchangeHelper.setBody(value);
                } catch(e2) {
                  console.error("Fallback setBody also failed: " + e2);
                }
              }
            }
            
            function getBody() {
              try {
                var bodyStr = exchangeHelper.getBodyAsString();
                return bodyStr ? JSON.parse(bodyStr) : null;
              } catch(e) {
                console.error("Error in getBody: " + e);
                return exchangeHelper.getBody();
              }
            }
            
            function stringify(obj) {
              return JSON.stringify(obj);
            }
            
            // Verify ExchangeHelper is accessible
            if (typeof exchangeHelper === 'undefined') {
              console.error("ExchangeHelper is not available!");
            } else {
              console.debug("ExchangeHelper is ready");
            }
            """;

        try {
            engine.eval(utilityFunctions);
            log.debug(" Utility functions setup completed");

        } catch (ScriptException e) {
            log.error(" Failed to setup utility functions: {}", e.getMessage());
            throw e;
        }

        // 7. Test function availability
        try {
            Object testResult = engine.eval("typeof setProperty");
            log.debug(" setProperty type check: {}", testResult);

            if (!"function".equals(testResult)) {
                throw new RuntimeException("setProperty is not a function, type: " + testResult);
            }

            // Test if ExchangeHelper is accessible
            Object helperTest = engine.eval("typeof exchangeHelper");
            log.debug(" exchangeHelper type check: {}", helperTest);

        } catch (Exception e) {
            log.error(" Function availability check failed: {}", e.getMessage());
            throw e;
        }

        log.debug(" PreProcessor context setup completed with {} query params", javaQueryParams.size());
        return loggingCollector;
    }

    /**
     * Setup context for PostProcessor
     */
    private LoggingCollector setupPostProcessorContext(ScriptEngine engine, Exchange exchange) throws Exception {
        log.debug("Starting PostProcessor context setup...");

        // 1. Setup response data
        Object javaResponseBody = exchange.getIn().getBody();
        if (javaResponseBody != null) {
            String responseBodyJson = objectMapper.writeValueAsString(javaResponseBody);
            engine.eval("var responseBody = " + responseBodyJson + ";");
        } else {
            engine.eval("var responseBody = null;");
        }

        // 2. Setup processed parameters
        Object processedParams = exchange.getProperty("processedParams");
        if (processedParams != null) {
            String processedParamsJson = objectMapper.writeValueAsString(processedParams);
            engine.eval("var processedParams = " + processedParamsJson + ";");
        } else {
            engine.eval("var processedParams = null;");
        }

        // 3. Setup standalone ExchangeHelper
        ExchangeHelper helper = new ExchangeHelper(exchange);
        engine.put("exchangeHelper", helper);

        // 4. Setup logging collector with simple console bridge
        LoggingCollector loggingCollector = new LoggingCollector();
        ConsoleBridge consoleBridge = new ConsoleBridge(loggingCollector);
        engine.put("consoleBridge", consoleBridge);

        // 5. Setup utility functions
        String utilityFunctions = """
            var console = {
              log: function(message) {
                consoleBridge.log(String(message));
              },
              error: function(message) {
                consoleBridge.error(String(message));
              },
              debug: function(message) {
                consoleBridge.debug(String(message));
              }
            };
            
            function setResponseBody(newBody) {
              try {
                exchangeHelper.setBodyFromJS(JSON.stringify(newBody));
                console.debug("Response body updated");
              } catch(e) {
                console.error("Error in setResponseBody: " + e);
              }
            }
            
            function setHeader(key, value) {
              try {
                exchangeHelper.setHeader(String(key), String(value));
              } catch(e) {
                console.error("Error in setHeader: " + e);
              }
            }
            
            function getProperty(key) {
              try {
                var result = exchangeHelper.getPropertyAsString(String(key));
                return result ? JSON.parse(result) : null;
              } catch(e) {
                console.error("Error in getProperty: " + e);
                return exchangeHelper.getProperty(String(key));
              }
            }
            
            function stringify(obj) {
              return JSON.stringify(obj);
            }
            """;

        engine.eval(utilityFunctions);
        log.debug(" PostProcessor context setup completed");
        return loggingCollector;
    }

    /**
     * Extract query parameters from exchange
     */
    private Map<String, String> extractQueryParameters(Exchange exchange) {
        Map<String, String> params = new HashMap<>();

        try {
            // From CamelHttpQuery header
            String queryString = exchange.getIn().getHeader("CamelHttpQuery", String.class);
            if (queryString != null && !queryString.trim().isEmpty()) {
                String[] pairs = queryString.split("&");
                for (String pair : pairs) {
                    String[] keyValue = pair.split("=", 2);
                    if (keyValue.length == 2) {
                        String key = URLDecoder.decode(keyValue[0], "UTF-8");
                        String value = URLDecoder.decode(keyValue[1], "UTF-8");
                        params.put(key, value);
                    }
                }
            }

            // From individual headers
            Map<String, Object> headers = exchange.getIn().getHeaders();
            headers.entrySet().stream()
                    .filter(entry -> entry.getKey().startsWith("CamelHttpQuery."))
                    .forEach(entry -> {
                        String paramName = entry.getKey().substring("CamelHttpQuery.".length());
                        params.put(paramName, entry.getValue().toString());
                    });

        } catch (Exception e) {
            log.warn("Error extracting query parameters: {}", e.getMessage());
        }

        return params;
    }
}