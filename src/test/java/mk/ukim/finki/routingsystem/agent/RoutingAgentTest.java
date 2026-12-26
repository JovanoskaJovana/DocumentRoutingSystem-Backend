package mk.ukim.finki.routingsystem.agent;

import mk.ukim.finki.routingsystem.agent.ConversationEntry.ToolResult;
import mk.ukim.finki.routingsystem.model.Company;
import mk.ukim.finki.routingsystem.model.Department;
import mk.ukim.finki.routingsystem.model.dto.Routing.TitleAndBody;
import mk.ukim.finki.routingsystem.repository.DepartmentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/**
 * Marija's document: a person understands it in 5 seconds, but no keyword matches.
 * The model is a fake that reads its lines from a script, so the tests are free, fast and always the same.
 */
class RoutingAgentTest {

  private static final Long COMPANY = 1L;
  private static final TitleAndBody MARIJAS_DOCUMENT = new TitleAndBody("Question",
          "I'm expecting a baby in March and would like to know how my leave works.");

  private final DepartmentRepository departmentRepository = mock(DepartmentRepository.class);

  @BeforeEach
  void setUp() {
    Company company = new Company();
    when(departmentRepository.findAllByCompany_Id(COMPANY)).thenReturn(List.of(
            new Department("Finance", "FN", company), new Department("Legal", "LG", company),
            new Department("Human Resources", "HR", company), new Department("IT", "IT", company)));
  }

  @Test
  void looksUpTheDepartmentsAndChoosesOne() {
    ScriptedModel model = new ScriptedModel(
            ask("get_departments", Map.of()),
            ask("choose_department", Map.of("department", "HR", "reason", "It is about parental leave.")));

    DepartmentSuggestion suggestion = agent(model).suggestDepartment(COMPANY, MARIJAS_DOCUMENT);

    assertThat(suggestion).isEqualTo(new DepartmentSuggestion("HR", "It is about parental leave."));
  }

  @Test
  void anInventedDepartmentIsRefusedAndTheModelCanTryAgain() {
    ScriptedModel model = new ScriptedModel(
            ask("choose_department", Map.of("department", "Marketing", "reason", "It sounds right.")),
            ask("choose_department", Map.of("department", "HR", "reason", "It is about parental leave.")));

    DepartmentSuggestion suggestion = agent(model).suggestDepartment(COMPANY, MARIJAS_DOCUMENT);

    assertThat(suggestion.departmentKey()).isEqualTo("HR");
    assertThat(model.lastToolResult()).contains("does not exist", "FN", "HR", "IT", "LG");
  }

  @Test
  void aCompanyFromTheModelIsIgnored() {
    ScriptedModel model = new ScriptedModel(
            ask("get_departments", Map.of("companyId", "7")),
            ask("choose_department", Map.of("department", "HR", "companyId", "7", "reason", "Parental leave.")));

    agent(model).suggestDepartment(COMPANY, MARIJAS_DOCUMENT);

    verify(departmentRepository).findAllByCompany_Id(COMPANY);
    verifyNoMoreInteractions(departmentRepository);
  }

  @Test
  void aToolThatDoesNotExistDoesNothing() {
    ScriptedModel model = new ScriptedModel(
            ask("approve_document", Map.of()),
            ask("choose_department", Map.of("department", "HR", "reason", "Parental leave.")));

    DepartmentSuggestion suggestion = agent(model).suggestDepartment(COMPANY, MARIJAS_DOCUMENT);

    assertThat(model.lastToolResult()).contains("there is no tool with this name");
    assertThat(suggestion.departmentKey()).isEqualTo("HR");
  }

  @Test
  void aModelThatNeverDecidesIsStopped() {
    ScriptedModel model = new ScriptedModel(ask("get_departments", Map.of()));

    DepartmentSuggestion suggestion = agent(model).suggestDepartment(COMPANY, MARIJAS_DOCUMENT);

    assertThat(suggestion.departmentKey()).isNull();
    assertThat(model.calls).isEqualTo(RoutingAgent.MAX_STEPS);
  }

  private RoutingAgent agent(AiModel model) {
    return new RoutingAgent(model, departmentRepository);
  }

  private static ModelReply ask(String tool, Map<String, String> arguments) {
    return new ModelReply("", List.of(new ToolRequest("request-" + tool, tool, arguments)));
  }

  /** Says its lines one after the other and then repeats the last one. */
  private static class ScriptedModel implements AiModel {

    private final List<ModelReply> script;
    private List<ConversationEntry> lastConversation = List.of();
    private int calls;

    ScriptedModel(ModelReply... script) {
      this.script = List.of(script);
    }

    @Override
    public ModelReply reply(List<ConversationEntry> conversation, List<ToolDescription> tools) {
      lastConversation = conversation;
      return script.get(Math.min(calls++, script.size() - 1));
    }

    String lastToolResult() {
      return ((ToolResult) lastConversation.getLast()).text();
    }
  }
}
