package mk.ukim.finki.routingsystem.outbox;

import mk.ukim.finki.routingsystem.model.Company;
import mk.ukim.finki.routingsystem.model.Department;
import mk.ukim.finki.routingsystem.model.Employee;
import mk.ukim.finki.routingsystem.model.documentEntities.Document;
import mk.ukim.finki.routingsystem.model.documentEntities.DocumentVersion;
import mk.ukim.finki.routingsystem.model.enumerations.DocumentStatus;
import mk.ukim.finki.routingsystem.model.enumerations.EmployeeType;
import mk.ukim.finki.routingsystem.model.enumerations.Role;
import mk.ukim.finki.routingsystem.repository.*;
import mk.ukim.finki.routingsystem.service.DocumentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * A decision and its outbox event are saved together or not at all.
 */
@SpringBootTest
@Testcontainers
@TestPropertySource(properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.show-sql=false",
        "jwt.secret=dGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQtMTIzNDU2Nzg=",
        "jwt.expiration=3600000"
})
class OutboxIT {

  @Container
  @ServiceConnection
  static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

  @Autowired
  private DocumentService documentService;
  @Autowired
  private OutboxWriter outboxWriter;
  @Autowired
  private OutboxEventRepository outboxEventRepository;
  @Autowired
  private CompanyRepository companyRepository;
  @Autowired
  private DepartmentRepository departmentRepository;
  @Autowired
  private EmployeeRepository employeeRepository;
  @Autowired
  private DocumentRepository documentRepository;
  @Autowired
  private DocumentVersionRepository documentVersionRepository;
  @Autowired
  private TransactionTemplate transactionTemplate;

  private Company company;
  private Department department;
  private Employee signatory;

  @BeforeEach
  void setUp() {
    String suffix = UUID.randomUUID().toString().substring(0, 8);
    company = companyRepository.save(new Company(null, "Outbox Co " + suffix, "OUT-" + suffix, true));
    department = departmentRepository.save(new Department("Finance", "FN", company));

    Employee employee = new Employee("s-" + suffix + "@outbox.test", "{noop}password", "Alice", "Signatory",
            department, Role.EMPLOYEE, EmployeeType.SIGNATORY);
    employee.setCompany(company);
    signatory = employeeRepository.save(employee);
  }

  @Test
  void approvingSavesOneUnsentEvent() {
    Long documentId = createRoutedDocument();

    documentService.approveDocument(documentId, signatory.getId(), company.getId());

    assertThat(statusOf(documentId)).isEqualTo(DocumentStatus.APPROVED);
    assertThat(eventsOf(documentId)).singleElement().satisfies(event -> {
      assertThat(event.getSentAt()).isNull();
      assertThat(event.getPayload()).contains("\"decision\":\"APPROVED\"", event.getEventId().toString());
    });
  }

  @Test
  void rejectingSavesOneUnsentEvent() {
    Long documentId = createRoutedDocument();

    documentService.rejectDocument(documentId, signatory.getId(), company.getId());

    assertThat(eventsOf(documentId)).singleElement()
            .satisfies(event -> assertThat(event.getPayload()).contains("\"decision\":\"REJECTED\""));
  }

  @Test
  void rollbackRemovesBothTheDecisionAndTheEvent() {
    Long documentId = createRoutedDocument();

    transactionTemplate.executeWithoutResult(tx -> {
      documentService.approveDocument(documentId, signatory.getId(), company.getId());
      tx.setRollbackOnly();
    });

    assertThat(statusOf(documentId)).isEqualTo(DocumentStatus.ROUTED);
    assertThat(eventsOf(documentId)).isEmpty();
  }

  @Test
  void writingAnEventOutsideATransactionFails() {
    assertThatThrownBy(() -> outboxWriter.documentDecided(1L, 1L, 1L, DocumentStatus.APPROVED))
            .isInstanceOf(IllegalTransactionStateException.class);
  }

  private DocumentStatus statusOf(Long documentId) {
    return documentRepository.findById(documentId).orElseThrow().getDocumentStatus();
  }

  private List<OutboxEvent> eventsOf(Long documentId) {
    return outboxEventRepository.findAll().stream()
            .filter(event -> event.getEventKey().equals(documentId.toString()))
            .toList();
  }

  private Long createRoutedDocument() {
    return transactionTemplate.execute(status -> {
      Document document = new Document();
      document.setTitle("Outbox document " + UUID.randomUUID());
      document.setCompany(company);
      document.setUploadedByEmployee(signatory);
      document.setUploadDateTime(LocalDateTime.now());
      document.setRoutedToDepartment(department);
      document.setRoutedToEmployees(new HashSet<>(Set.of(signatory)));
      document.setDocumentStatus(DocumentStatus.ROUTED);
      documentRepository.save(document);

      DocumentVersion version = new DocumentVersion(document, 1, "outbox.pdf", new byte[]{1, 2, 3},
              "No made changes.", signatory, LocalDateTime.now());
      documentVersionRepository.save(version);

      document.setCurrentDocumentVersion(version);
      documentRepository.save(document);
      return document.getId();
    });
  }
}
