package com.hedley.mcp_start.model;

import com.fasterxml.jackson.annotation.JsonProperty;

public record JsonRpcResponse(
    @JsonProperty("jsonrpc") String jsonrpc,
    @JsonProperty("id") String id,
    @JsonProperty("result") Object result,
    @JsonProperty("error") JsonRpcError error
) {
    public JsonRpcResponse {
        if (jsonrpc == null) {
            jsonrpc = "2.0";
        }
    }
    
    public static JsonRpcResponse success(String id, Object result) {
        return new JsonRpcResponse("2.0", id, result, null);
    }
    
    public static JsonRpcResponse error(String id, int code, String message) {
        return new JsonRpcResponse("2.0", id, null, new JsonRpcError(code, message));
    }
}
