package com.th.dynamic.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.InetAddress;
import java.net.UnknownHostException;

@Service
@RequiredArgsConstructor
@Slf4j
public class NodeService {

    @Value("${app.node.id:#{null}}")
    private String configuredNodeId;

    @Value("${server.port:8080}")
    private int serverPort;

    private String nodeId;

    public String getNodeId() {
        if (nodeId == null) {
            nodeId = configuredNodeId != null ? configuredNodeId : generateNodeId();
        }
        return nodeId;
    }

    public String getNodeAddress() {
        try {
            return InetAddress.getLocalHost().getHostAddress();
        } catch (UnknownHostException e) {
            log.warn("Unable to get local host address, using localhost");
            return "localhost";
        }
    }

    public int getNodePort() {
        return serverPort;
    }

    private String generateNodeId() {
        try {
            String hostname = InetAddress.getLocalHost().getHostName();
            return hostname + "-" + serverPort;
        } catch (UnknownHostException e) {
            return "unknown-" + System.currentTimeMillis();
        }
    }
}