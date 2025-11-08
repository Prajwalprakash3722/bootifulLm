package me.devcoffee.mcp_demo.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class FunctionCall {
    private String name;
    private Map<String, String> arguments;
}
