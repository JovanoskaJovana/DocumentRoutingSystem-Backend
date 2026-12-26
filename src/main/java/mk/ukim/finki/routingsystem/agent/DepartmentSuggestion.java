package mk.ukim.finki.routingsystem.agent;

/**
 * What the agent suggests to the person who routes the document.
 *
 * @param departmentKey the suggested department, or null when the agent could not decide
 * @param reason        why, in words a person can check
 */
public record DepartmentSuggestion(String departmentKey, String reason) {

  static DepartmentSuggestion none(String reason) {
    return new DepartmentSuggestion(null, reason);
  }
}
