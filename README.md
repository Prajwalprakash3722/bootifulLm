# AI Tool Calling Service with Human In Loop

## How It Works (The Flow)

1.  **User Input:** You type a command (e.g., "Create a user named Bob and add his book 'Design Thinking'").
2.  **LLM Decision:** The command is sent to the LLM along with the available tools. The LLM figures out the required steps.
    * *Simple:* One tool call (e.g., `findBooksByAuthor`).
    * *Multi-Step:* Multiple tool calls in sequence (e.g., `createUser` then `addBook`).
3.  **Check for Change:** The system checks if the suggested tool(s) perform a **Create, Update, or Delete (CUD)** operation.
4.  **Confirmation Gate:**
    * **If CUD:** The operation is paused. You must manually click a button to **Confirm** or **Reject** the action.
    * **If Read Only:** The operation runs automatically.
5.  **Result:** The final result or rejection message is shown.

## Example of Multi-Step

The LLM can combine simple tools to handle complex requests:

* **Command:** "Create a user called Bob with email bob@test.com and his book named Design Thinking."
* **Action Sequence:** The LLM decides to call `createUser(...)` followed by `addBook(...)`.

_this project was developed using llm_