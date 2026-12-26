package mk.ukim.finki.routingsystem.agent;

import java.util.List;

/**
 * One answer from the model: some text, and the tools it asks for (none when it is finished).
 */
public record ModelReply(String text, List<ToolRequest> toolRequests) {
}
