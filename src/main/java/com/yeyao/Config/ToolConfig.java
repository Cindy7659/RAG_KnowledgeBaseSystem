package com.yeyao.Config;

import com.yeyao.Tools.TimeTool;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ToolConfig {

    @Bean
    public TimeTool timeTool() {
        return new TimeTool();
    }

    @Bean
    public ToolCallbackProvider toolCallbackProvider(TimeTool timeTool) {
        return MethodToolCallbackProvider.builder()
                .toolObjects(timeTool)
                .build();
    }
}
