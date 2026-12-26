package mk.ukim.finki.routingsystem.agent;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.extern.slf4j.Slf4j;
import mk.ukim.finki.routingsystem.agent.ConversationEntry.ModelTurn;
import mk.ukim.finki.routingsystem.agent.ConversationEntry.Task;
import mk.ukim.finki.routingsystem.agent.ConversationEntry.ToolResult;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Sends the conversation to Claude and translates between our own classes and its JSON.
 * No decisions are made here; those belong to {@link RoutingAgent}.
 */
@Slf4j
public class ClaudeModel implements AiModel {

  private static final String MODEL = "claude-haiku-5-5";
  private static final int MAX_REPLY_TOKENS = 1024;

  private final RestClient restClient;

  /**
   * @param apiKey a password: it comes from the environment and never from the code or from git
   */
  public ClaudeModel(String apiKey) {
    JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory();
    requestFactory.setReadTimeout(Duration.ofSeconds(30));

    this.restClient = RestClient.builder()
            .requestFactory(requestFactory)
            .baseUrl("https://api.anthropic.com")
            .defaultHeader("x-api-key", apiKey)
            .defaultHeader("anthropic-version", "2026-10-21")
            .build();
  }

  @Override
  public ModelReply reply(List<ConversationEntry> conversation, List<ToolDescription> tools) {
    Map<String, Object> request = Map.of(
            "model", MODEL,
            "max_tokens", MAX_REPLY_TOKENS,
            "thinking", Map.of("type", "disabled"),
            "tools", tools.stream().map(ClaudeModel::toJson).toList(),
            "messages", messages(conversation));

    Response response = restClient.post()
            .uri("/v1/messages")
            .contentType(MediaType.APPLICATION_JSON)
            .body(request)
            .retrieve()
            .body(Response.class);

    if (response == null || response.content() == null) {
      throw new IllegalStateException("Claude sent an empty response");
    }
    if (response.usage() != null) {
      log.info("Claude read {} tokens and wrote {}", response.usage().inputTokens(), response.usage().outputTokens());
    }
    return toReply(response.content());
  }

  private static List<Map<String, Object>> messages(List<ConversationEntry> conversation) {
    List<Map<String, Object>> messages = new ArrayList<>();
    List<Map<String, Object>> results = new ArrayList<>();

    for (ConversationEntry entry : conversation) {
      switch (entry) {
        case Task task -> messages.add(Map.of("role", "user", "content", task.text()));
        case ModelTurn turn -> {
          // All results of one step belong together in one message.
          results = new ArrayList<>();
          messages.add(Map.of("role", "assistant", "content", blocks(turn.reply())));
        }
        case ToolResult result -> {
          if (results.isEmpty()) {
            messages.add(Map.of("role", "user", "content", results));
          }
          results.add(Map.of("type", "tool_result", "tool_use_id", result.requestId(), "content", result.text()));
        }
      }
    }
    return messages;
  }

  private static List<Map<String, Object>> blocks(ModelReply reply) {
    List<Map<String, Object>> blocks = new ArrayList<>();
    if (!reply.text().isBlank()) {
      blocks.add(Map.of("type", "text", "text", reply.text()));
    }
    for (ToolRequest request : reply.toolRequests()) {
      blocks.add(Map.of("type", "tool_use", "id", request.id(), "name", request.tool(), "input", request.arguments()));
    }
    return blocks;
  }

  private static Map<String, Object> toJson(ToolDescription tool) {
    Map<String, Object> properties = new LinkedHashMap<>();
    tool.parameters().forEach((name, meaning) ->
            properties.put(name, Map.of("type", "string", "description", meaning)));

    return Map.of(
            "name", tool.name(),
            "description", tool.description(),
            "input_schema", Map.of(
                    "type", "object",
                    "properties", properties,
                    "required", List.copyOf(properties.keySet())));
  }

  private static ModelReply toReply(List<Block> content) {
    StringBuilder text = new StringBuilder();
    List<ToolRequest> toolRequests = new ArrayList<>();

    for (Block block : content) {
      if ("text".equals(block.type())) {
        text.append(block.text());
      } else if ("tool_use".equals(block.type())) {
        Map<String, String> arguments = new LinkedHashMap<>();
        if (block.input() != null) {
          block.input().forEach((name, value) -> arguments.put(name, String.valueOf(value)));
        }
        toolRequests.add(new ToolRequest(block.id(), block.name(), arguments));
      }
    }
    return new ModelReply(text.toString(), toolRequests);
  }

  record Response(List<Block> content, Usage usage) {
  }

  record Block(String type, String text, String id, String name, Map<String, Object> input) {
  }

  record Usage(@JsonProperty("input_tokens") int inputTokens, @JsonProperty("output_tokens") int outputTokens) {
  }
}
