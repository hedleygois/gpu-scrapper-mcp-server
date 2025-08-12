package com.hedley.mcp_start;

import com.hedley.mcp_start.config.WebSocketConfig;
import com.hedley.mcp_start.tools.SqliteTools;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.Arrays;

@SpringBootApplication(scanBasePackages = "com.hedley.mcp_start")
public class McpStartApplication {

    public static void main(String[] args) {
        SpringApplication.run(McpStartApplication.class, args);
    }

    @Configuration
    public static class ListTools {
        
        @Bean
        public List<ToolCallback> hedTools(SqliteTools tools) {
            return Arrays.asList(ToolCallbacks.from(tools));
        }
    }
}
