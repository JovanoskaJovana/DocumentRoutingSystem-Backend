package mk.ukim.finki.routingsystem.agent;

import java.util.List;

/**
 * A model that reads a conversation and writes the next reply. It can do nothing else.
 */
public interface AiModel {

  ModelReply reply(List<ConversationEntry> conversation, List<ToolDescription> tools);
}
