package mk.ukim.finki.routingsystem.agent;

import java.util.Map;

/**
 * What the model is told about a tool. The model never sees the code behind it.
 *
 * @param parameters the name of each argument and what it means
 */
public record ToolDescription(String name, String description, Map<String, String> parameters) {
}
