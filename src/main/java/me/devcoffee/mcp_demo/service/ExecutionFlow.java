package me.devcoffee.mcp_demo.service;

import lombok.Data;
import me.devcoffee.mcp_demo.dto.ConversationMessage;
import me.devcoffee.mcp_demo.dto.FunctionCall;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Tracks execution flow for multi-step AI operations
 * Handles recursive LLM calls, safety checks, and confirmation tracking
 */
@Data
public class ExecutionFlow {

    // Configuration
    private static final int MAX_ITERATIONS = 10;
    private static final int MAX_EXECUTION_TIME_SECONDS = 60;

    // Flow state
    private final String flowId;
    private final String originalPrompt;
    private final Instant startTime;
    private final List<ExecutionStep> steps;
    private final Map<String, Object> context;
    private final List<ConversationMessage> conversationHistory;

    private int currentIteration;
    private FlowStatus status;
    private String errorMessage;

    public ExecutionFlow(String originalPrompt) {
        this.flowId = java.util.UUID.randomUUID().toString();
        this.originalPrompt = originalPrompt;
        this.startTime = Instant.now();
        this.steps = new ArrayList<>();
        this.context = new HashMap<>();
        this.conversationHistory = new ArrayList<>();
        this.currentIteration = 0;
        this.status = FlowStatus.RUNNING;
        // adding user conversation to provide context
        this.conversationHistory.add(ConversationMessage.userMessage(originalPrompt));
    }

    public void addStep(ExecutionStep step) {
        steps.add(step);
        currentIteration++;
    }

    public boolean isRunning() {
        return status == FlowStatus.RUNNING;
    }

    public boolean canContinue() {
        if (currentIteration >= MAX_ITERATIONS) {
            status = FlowStatus.MAX_ITERATIONS_REACHED;
            errorMessage = "Maximum iterations (" + MAX_ITERATIONS + ") reached";
            return false;
        }

        long elapsedSeconds = Instant.now().getEpochSecond() - startTime.getEpochSecond();
        if (elapsedSeconds > MAX_EXECUTION_TIME_SECONDS) {
            status = FlowStatus.TIMEOUT;
            errorMessage = "Execution timeout (" + MAX_EXECUTION_TIME_SECONDS + "s) reached";
            return false;
        }

        return status == FlowStatus.RUNNING;
    }

    public void complete() {
        status = FlowStatus.COMPLETED;
    }

    public void fail(String error) {
        status = FlowStatus.FAILED;
        errorMessage = error;
    }

    public List<ExecutionStep> getPendingConfirmations() {
        List<ExecutionStep> pending = new ArrayList<>();
        for (ExecutionStep step : steps) {
            if (step.getStatus() == StepStatus.PENDING_CONFIRMATION) {
                pending.add(step);
            }
        }
        return pending;
    }

    public boolean hasPendingConfirmations() {
        return !getPendingConfirmations().isEmpty();
    }

    /**
     * Add function call to conversation history
     */
    public void addFunctionCallToHistory(FunctionCall functionCall) {
        conversationHistory.add(ConversationMessage.assistantFunctionCall(functionCall));
    }

    /**
     * Add function result to conversation history
     */
    public void addFunctionResultToHistory(String functionName, String result) {
        conversationHistory.add(ConversationMessage.functionResult(functionName, result));
    }

    /**
     * Add assistant text message to conversation history
     */
    public void addAssistantMessageToHistory(String message) {
        conversationHistory.add(ConversationMessage.assistantMessage(message));
    }

    /**
     * Get conversation history for LLM
     */
    public List<ConversationMessage> getConversationHistory() {
        return new ArrayList<>(conversationHistory);
    }

    /**
     * Single step in the execution flow
     */
    @Data
    public static class ExecutionStep {
        private final int stepNumber;
        private final FunctionCall functionCall;
        private final boolean requiresConfirmation;
        private StepStatus status;
        private String result;
        private String errorMessage;
        private Instant timestamp;

        public ExecutionStep(int stepNumber, FunctionCall functionCall, boolean requiresConfirmation) {
            this.stepNumber = stepNumber;
            this.functionCall = functionCall;
            this.requiresConfirmation = requiresConfirmation;
            this.status = requiresConfirmation ? StepStatus.PENDING_CONFIRMATION : StepStatus.READY;
            this.timestamp = Instant.now();
        }

        public void markExecuted(String result) {
            this.status = StepStatus.EXECUTED;
            this.result = result;
        }

        public void markFailed(String error) {
            this.status = StepStatus.FAILED;
            this.errorMessage = error;
        }

        public void confirm() {
            if (status == StepStatus.PENDING_CONFIRMATION) {
                status = StepStatus.READY;
            }
        }

        public void reject() {
            status = StepStatus.REJECTED;
        }
    }

    public enum FlowStatus {
        RUNNING,
        COMPLETED,
        FAILED,
        MAX_ITERATIONS_REACHED,
        TIMEOUT
    }

    public enum StepStatus {
        PENDING_CONFIRMATION,  // Waiting for human confirmation
        READY,                 // Ready to execute
        EXECUTED,              // Successfully executed
        FAILED,                // Execution failed
        REJECTED               // User rejected
    }
}
