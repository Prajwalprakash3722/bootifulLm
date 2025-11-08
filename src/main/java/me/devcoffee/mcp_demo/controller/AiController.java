package me.devcoffee.mcp_demo.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpSession;
import me.devcoffee.mcp_demo.client.LLMClient;
import me.devcoffee.mcp_demo.dto.FunctionCall;
import me.devcoffee.mcp_demo.dto.LLMResponse;
import me.devcoffee.mcp_demo.dto.ToolDefinition;
import me.devcoffee.mcp_demo.service.ExecutionFlow;
import me.devcoffee.mcp_demo.service.FunctionRegistry;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.*;

@Controller
public class AiController {

    @Autowired
    private LLMClient llmClient;

    @Lazy
    @Autowired
    private FunctionRegistry functionRegistry;

    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * Display the main page
     */
    @GetMapping("/")
    public String index(Model model) {
        model.addAttribute("state", "initial");
        return "index";
    }

    /**
     * Process user command - Unified endpoint for single and multi-step operations
     * The LLM decides if multiple steps are needed
     */
    @PostMapping("/command")
    public String processCommand(
            @RequestParam("prompt") String prompt,
            HttpSession session,
            Model model) {

        System.out.println("\n=== Processing Command ===");
        System.out.println("User prompt: " + prompt);

        // Create new execution flow
        ExecutionFlow flow = new ExecutionFlow(prompt);
        session.setAttribute("executionFlow", flow);

        // Start multi-step execution (works for single-step too)
        return continueMultiStepExecution(flow, session, model);
    }

    /**
     * Format function call for human-readable display
     */
    private String formatFunctionCall(FunctionCall functionCall) {
        StringBuilder sb = new StringBuilder();
        sb.append(functionCall.getName()).append("(");

        List<String> argsList = new ArrayList<>();
        functionCall.getArguments().forEach((key, value) ->
            argsList.add(key + ": '" + value + "'")
        );

        sb.append(String.join(", ", argsList));
        sb.append(")");

        return sb.toString();
    }

    /**
     * Multi-step execution endpoint - handles complex requests with recursive LLM calls
     * Example: "Create a user called Bob with email bob@test.com & add a book named Design Thinking"
     */
    @PostMapping("/command/multi-step")
    public String processMultiStepCommand(
            @RequestParam("prompt") String prompt,
            HttpSession session,
            Model model) {

        System.out.println("\n=== Multi-Step Command ===");
        System.out.println("Original prompt: " + prompt);

        // Create or retrieve execution flow from session
        ExecutionFlow flow = getOrCreateFlow(session, prompt);

        // Main execution loop
        while (flow.canContinue()) {
            System.out.println("\n--- Iteration " + flow.getCurrentIteration() + " ---");

            // Get next LLM suggestion with conversation history
            LLMResponse response = llmClient.processPromptWithHistory(
                    "",  // Empty prompt since we have full history
                    functionRegistry.getAllToolDefinitions(),
                    flow.getConversationHistory()
            );

            // Check if LLM suggests a function call
            if (!response.hasFunctionCall()) {
                // LLM says task is complete - no more function calls needed
                System.out.println("LLM completed the task - no more function calls");
                flow.complete();

                if (response.getTextResponse() != null) {
                    flow.addAssistantMessageToHistory(response.getTextResponse());
                }

                break;
            }

            FunctionCall functionCall = response.getFunctionCall();
            System.out.println("LLM suggests: " + functionCall.getName());

            // Get function metadata to check confirmation requirement
            FunctionRegistry.FunctionMetadata metadata =
                    functionRegistry.getFunction(functionCall.getName());

            if (metadata == null) {
                flow.fail("Unknown function: " + functionCall.getName());
                break;
            }

            // Create execution step
            ExecutionFlow.ExecutionStep step = new ExecutionFlow.ExecutionStep(
                    flow.getCurrentIteration(),
                    functionCall,
                    metadata.requiresConfirmation()
            );

            flow.addStep(step);

            // Check if confirmation is needed
            if (metadata.requiresConfirmation()) {
                System.out.println("Function requires confirmation - pausing for user input");

                // Add function call to history
                flow.addFunctionCallToHistory(functionCall);

                // Store flow in session
                session.setAttribute("executionFlow", flow);

                // Show batch confirmation UI
                return showBatchConfirmationPage(flow, model);
            } else {
                // Execute immediately (read operation)
                System.out.println("Executing read operation immediately: " + functionCall.getName());

                // Add function call to history
                flow.addFunctionCallToHistory(functionCall);

                // Execute the function
                String result = functionRegistry.invokeFunction(
                        functionCall.getName(),
                        functionCall.getArguments()
                );

                System.out.println("Result: " + result);

                // Mark step as executed
                step.markExecuted(result);

                // Add result to conversation history
                flow.addFunctionResultToHistory(functionCall.getName(), result);
            }
        }

        // Flow completed or failed - clear session
        session.removeAttribute("executionFlow");
        return showMultiStepResults(flow, model);
    }

    /**
     * Confirm batch of pending operations
     */
    @PostMapping("/command/confirm-batch")
    public String confirmBatch(
            @RequestParam("action") String action,
            HttpSession session,
            Model model) {

        System.out.println("\n=== Batch Confirmation ===");
        System.out.println("Action: " + action);

        ExecutionFlow flow = (ExecutionFlow) session.getAttribute("executionFlow");

        if (flow == null) {
            model.addAttribute("state", "result");
            model.addAttribute("result", "Error: No active execution flow");
            return "index";
        }

        if ("reject".equals(action)) {
            // User rejected - abort flow
            flow.fail("User rejected operations");
            session.removeAttribute("executionFlow");

            model.addAttribute("state", "result");
            model.addAttribute("result", "Operations rejected by user. No changes were made.");
            return "index";
        }

        // User confirmed - execute all pending confirmations
        List<ExecutionFlow.ExecutionStep> pendingSteps = flow.getPendingConfirmations();

        System.out.println("Executing " + pendingSteps.size() + " pending operations");

        for (ExecutionFlow.ExecutionStep step : pendingSteps) {
            try {
                step.confirm();

                // Execute the function
                String result = functionRegistry.invokeFunction(
                        step.getFunctionCall().getName(),
                        step.getFunctionCall().getArguments()
                );

                System.out.println("Executed: " + step.getFunctionCall().getName() + " -> " + result);

                // Mark as executed
                step.markExecuted(result);

                // Add result to conversation history
                flow.addFunctionResultToHistory(
                        step.getFunctionCall().getName(),
                        result
                );

            } catch (Exception e) {
                System.err.println("Error executing step: " + e.getMessage());
                step.markFailed(e.getMessage());
                flow.fail("Execution failed: " + e.getMessage());
                break;
            }
        }

        // Continue multi-step execution
        if (flow.isRunning()) {
            // Keep flow in session and continue
            session.setAttribute("executionFlow", flow);
            return continueMultiStepExecution(flow, session, model);
        } else {
            // Flow completed or failed - clear session
            session.removeAttribute("executionFlow");
            return showMultiStepResults(flow, model);
        }
    }

    /**
     * Continue multi-step execution with existing flow
     */
    private String continueMultiStepExecution(ExecutionFlow flow, HttpSession session, Model model) {
        System.out.println("\n=== Continuing Multi-Step Execution ===");

        // Continue the execution loop
        while (flow.canContinue()) {
            System.out.println("\n--- Iteration " + flow.getCurrentIteration() + " ---");

            // Get next LLM suggestion with conversation history
            LLMResponse response = llmClient.processPromptWithHistory(
                    "",  // Empty prompt since we have full history
                    functionRegistry.getAllToolDefinitions(),
                    flow.getConversationHistory()
            );

            // Check if LLM suggests a function call
            if (!response.hasFunctionCall()) {
                // LLM says task is complete - no more function calls needed
                System.out.println("LLM completed the task - no more function calls");
                flow.complete();

                if (response.getTextResponse() != null) {
                    flow.addAssistantMessageToHistory(response.getTextResponse());
                }

                break;
            }

            FunctionCall functionCall = response.getFunctionCall();
            System.out.println("LLM suggests: " + functionCall.getName());

            // Get function metadata to check confirmation requirement
            FunctionRegistry.FunctionMetadata metadata =
                    functionRegistry.getFunction(functionCall.getName());

            if (metadata == null) {
                flow.fail("Unknown function: " + functionCall.getName());
                break;
            }

            // Create execution step
            ExecutionFlow.ExecutionStep step = new ExecutionFlow.ExecutionStep(
                    flow.getCurrentIteration(),
                    functionCall,
                    metadata.requiresConfirmation()
            );

            flow.addStep(step);

            // Check if confirmation is needed
            if (metadata.requiresConfirmation()) {
                System.out.println("Function requires confirmation - pausing for user input");

                // Add function call to history
                flow.addFunctionCallToHistory(functionCall);

                // Store flow in session
                session.setAttribute("executionFlow", flow);

                // Show batch confirmation UI
                return showBatchConfirmationPage(flow, model);
            } else {
                // Execute immediately (read operation)
                System.out.println("Executing read operation immediately: " + functionCall.getName());

                // Add function call to history
                flow.addFunctionCallToHistory(functionCall);

                // Execute the function
                String result = functionRegistry.invokeFunction(
                        functionCall.getName(),
                        functionCall.getArguments()
                );

                System.out.println("Result: " + result);

                // Mark step as executed
                step.markExecuted(result);

                // Add result to conversation history
                flow.addFunctionResultToHistory(functionCall.getName(), result);
            }
        }

        // Flow completed or failed - clear session
        session.removeAttribute("executionFlow");
        return showMultiStepResults(flow, model);
    }

    /**
     * Get or create execution flow from session
     */
    private ExecutionFlow getOrCreateFlow(HttpSession session, String prompt) {
        ExecutionFlow flow = (ExecutionFlow) session.getAttribute("executionFlow");

        if (flow == null) {
            flow = new ExecutionFlow(prompt);
            session.setAttribute("executionFlow", flow);
        }

        return flow;
    }

    /**
     * Show batch confirmation page with all pending operations
     */
    private String showBatchConfirmationPage(ExecutionFlow flow, Model model) {
        List<ExecutionFlow.ExecutionStep> pending = flow.getPendingConfirmations();

        StringBuilder pendingOps = new StringBuilder();
        pendingOps.append("The following operations require confirmation:\n\n");

        for (ExecutionFlow.ExecutionStep step : pending) {
            pendingOps.append(step.getStepNumber() + 1).append(". ");
            pendingOps.append(formatFunctionCall(step.getFunctionCall()));
            pendingOps.append("\n");
        }

        model.addAttribute("state", "batch_confirmation");
        model.addAttribute("pendingOperations", pendingOps.toString());
        model.addAttribute("flowId", flow.getFlowId());

        return "index";
    }

    /**
     * Show multi-step execution results
     */
    private String showMultiStepResults(ExecutionFlow flow, Model model) {
        StringBuilder result = new StringBuilder();

        result.append("=== Multi-Step Execution Summary ===\n\n");
        result.append("Original Request: ").append(flow.getOriginalPrompt()).append("\n\n");
        result.append("Status: ").append(flow.getStatus()).append("\n");
        result.append("Total Steps: ").append(flow.getSteps().size()).append("\n\n");

        if (flow.getErrorMessage() != null) {
            result.append("Error: ").append(flow.getErrorMessage()).append("\n\n");
        }

        result.append("Execution Steps:\n");
        for (ExecutionFlow.ExecutionStep step : flow.getSteps()) {
            result.append(step.getStepNumber() + 1).append(". ");
            result.append(formatFunctionCall(step.getFunctionCall()));
            result.append(" → ").append(step.getStatus());

            if (step.getResult() != null) {
                result.append("\n   Result: ").append(step.getResult());
            }

            if (step.getErrorMessage() != null) {
                result.append("\n   Error: ").append(step.getErrorMessage());
            }

            result.append("\n");
        }

        model.addAttribute("state", "result");
        model.addAttribute("result", result.toString());

        return "index";
    }

}
