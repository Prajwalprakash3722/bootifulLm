package me.devcoffee.mcp_demo.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class LLMResponse {
    private String textResponse;
    private FunctionCall functionCall;

    public boolean hasFunctionCall() {
        return functionCall != null && functionCall.getName() != null;
    }
}
