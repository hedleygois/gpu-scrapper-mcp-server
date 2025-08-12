package com.hedley.mcp_start.model;

import com.fasterxml.jackson.annotation.JsonProperty;

public record JsonRpcRequest(
    @JsonProperty("jsonrpc") String jsonrpc,
    @JsonProperty("id") String id,
    @JsonProperty("method") String method,
    @JsonProperty("params") Object params
) {
    public JsonRpcRequest {
        if (jsonrpc == null) {
            jsonrpc = "2.0";
        }
    }
}
