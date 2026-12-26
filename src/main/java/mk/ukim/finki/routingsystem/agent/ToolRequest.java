package mk.ukim.finki.routingsystem.agent;

import java.util.Map;

/**
 * The model asks for a tool. This is only text: nothing happens until our code decides to do it.
 */
public record ToolRequest(String id, String tool, Map<String, String> arguments) {
}
