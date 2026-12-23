package mk.ukim.finki.routingsystem.notification;

import mk.ukim.finki.routingsystem.model.Company;
import mk.ukim.finki.routingsystem.model.Department;
import mk.ukim.finki.routingsystem.model.Employee;
import mk.ukim.finki.routingsystem.model.documentEntities.Document;
import mk.ukim.finki.routingsystem.model.enumerations.DocumentStatus;
import mk.ukim.finki.routingsystem.model.enumerations.EmployeeType;
import mk.ukim.finki.routingsystem.model.enumerations.Role;
import mk.ukim.finki.routingsystem.model.exceptions.DocumentNotFoundException;
import mk.ukim.finki.routingsystem.outbox.DocumentDecidedMessage;
import mk.ukim.finki.routingsystem.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * An event creates one notification, even if Kafka delivers it twice.
 */
@SpringBootTest
@Testcontainers
@TestPropertySource(properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.show-sql=false",
        "jwt.secret=dGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQtMTIzNDU2Nzg=",
        "jwt.expiration=3600000"
})
class NotificationIT {

  @Container
  @ServiceConnection
  static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

  @Autowired
  private NotificationService notificationService;
  @Autowired
  private NotificationRepository notificationRepository;
  @Autowired
  private ProcessedEventRepository processedEventRepository;
  @Autowired
  private CompanyRepository companyRepository;
  @Autowired
  private DepartmentRepository departmentRepository;
  @Autowired
  private EmployeeRepository employeeRepository;
  @Autowired
  private DocumentRepository documentRepository;

  private Company company;
  private Department department;
  private Employee signatory;

  @BeforeEach
  void setUp() {
    String suffix = UUID.randomUUID().toString().substring(0, 8);
    company = companyRepository.save(new Company(null, "Notify Co " + suffix, "NOT-" + suffix, true));
    department = departmentRepository.save(new Department("Finance", "FN", company));

    Employee employee = new Employee("s-" + suffix + "@notify.test", "{noop}password", "Alice", "Signatory",
            department, Role.EMPLOYEE, EmployeeType.SIGNATORY);
    employee.setCompany(company);
    signatory = employeeRepository.save(employee);
  }

  @Test
  void theSameEventTwiceCreatesOneNotification() {
    Document document = approvedDocument();
    DocumentDecidedMessage event = approved(document.getId());

    notificationService.notifyUploader(event);
    notificationService.notifyUploader(event);

    assertThat(notificationRepository.findByRecipient_IdOrderById(signatory.getId()))
            .singleElement()
            .satisfies(notification -> assertThat(notification.getMessage())
                    .isEqualTo("Your document \"" + document.getTitle() + "\" was approved."));
  }

  @Test
  void twoDifferentEventsCreateTwoNotifications() {
    Document document = approvedDocument();

    notificationService.notifyUploader(approved(document.getId()));
    notificationService.notifyUploader(approved(document.getId()));

    assertThat(notificationRepository.findByRecipient_IdOrderById(signatory.getId())).hasSize(2);
  }

  @Test
  void whenTheWorkFailsTheEventIsNotRecordedAsHandled() {
    DocumentDecidedMessage event = approved(-1L);

    assertThatThrownBy(() -> notificationService.notifyUploader(event))
            .isInstanceOf(DocumentNotFoundException.class);

    assertThat(processedEventRepository.existsById(event.eventId())).isFalse();
  }

  private DocumentDecidedMessage approved(Long documentId) {
    return new DocumentDecidedMessage(UUID.randomUUID(), documentId, company.getId(), signatory.getId(),
            DocumentStatus.APPROVED, LocalDateTime.now());
  }

  private Document approvedDocument() {
    Document document = new Document();
    document.setTitle("Notification document " + UUID.randomUUID());
    document.setCompany(company);
    document.setUploadedByEmployee(signatory);
    document.setUploadDateTime(LocalDateTime.now());
    document.setRoutedToDepartment(department);
    document.setDocumentStatus(DocumentStatus.APPROVED);
    return documentRepository.save(document);
  }
}
