package mk.ukim.finki.routingsystem.agent;

/**
 * One entry of the conversation. The model remembers nothing between two calls,
 * so the whole conversation is sent to it every time.
 */
public sealed interface ConversationEntry {

  record Task(String text) implements ConversationEntry {
  }

  record ModelTurn(ModelReply reply) implements ConversationEntry {
  }

  record ToolResult(String requestId, String text) implements ConversationEntry {
  }
}
