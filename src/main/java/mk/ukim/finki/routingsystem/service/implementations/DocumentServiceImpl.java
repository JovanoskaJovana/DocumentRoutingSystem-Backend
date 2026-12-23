package mk.ukim.finki.routingsystem.service.implementations;

import mk.ukim.finki.routingsystem.events.DocumentActionRequestedEvent;
import mk.ukim.finki.routingsystem.model.Company;
import mk.ukim.finki.routingsystem.model.Department;
import mk.ukim.finki.routingsystem.model.Employee;
import mk.ukim.finki.routingsystem.model.ManualReviewAction;
import mk.ukim.finki.routingsystem.model.documentEntities.Document;
import mk.ukim.finki.routingsystem.model.documentEntities.DocumentVersion;
import mk.ukim.finki.routingsystem.model.dto.Document.*;
import mk.ukim.finki.routingsystem.model.dto.DocumentVersion.CreateDocumentVersionDto;
import mk.ukim.finki.routingsystem.model.dto.DocumentVersion.DisplayDocumentVersionDto;
import mk.ukim.finki.routingsystem.model.dto.Routing.RoutingDecision;
import mk.ukim.finki.routingsystem.model.dto.Routing.TitleAndBody;
import mk.ukim.finki.routingsystem.model.enumerations.ActionType;
import mk.ukim.finki.routingsystem.model.enumerations.DocumentStatus;
import mk.ukim.finki.routingsystem.model.enumerations.EmployeeType;
import mk.ukim.finki.routingsystem.model.exceptions.*;
import mk.ukim.finki.routingsystem.outbox.OutboxWriter;
import mk.ukim.finki.routingsystem.repository.*;
import mk.ukim.finki.routingsystem.service.DocumentService;
import mk.ukim.finki.routingsystem.service.DocumentVersionService;
import mk.ukim.finki.routingsystem.service.mappers.DocumentMapper;
import mk.ukim.finki.routingsystem.service.routing.rules.DocumentRouter;
import mk.ukim.finki.routingsystem.service.routing.text.DocumentTextExtractor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Implementation of {@link DocumentService}
 */

@Service
public class DocumentServiceImpl implements DocumentService {

  public final DocumentRepository documentRepository;
  private final DocumentMapper documentMapper;
  private final EmployeeRepository employeeRepository;
  private final DocumentVersionService documentVersionService;
  private final DocumentRouter documentRouter;
  private final CompanyRepository companyRepository;

  private final DocumentTextExtractor documentTextExtractor;
  private final DepartmentRepository departmentRepository;
  private final ApplicationEventPublisher applicationEventPublisher;
  private final DocumentVersionRepository documentVersionRepository;
  private final ManualReviewActionRepository manualReviewActionRepository;
  private final OutboxWriter outboxWriter;

  public DocumentServiceImpl(DocumentRepository documentRepository, DocumentMapper documentMapper, EmployeeRepository employeeRepository, DocumentVersionService documentVersionService, DocumentRouter documentRouter, CompanyRepository companyRepository, DocumentTextExtractor documentTextExtractor, DepartmentRepository departmentRepository, ApplicationEventPublisher applicationEventPublisher, DocumentVersionRepository documentVersionRepository, ManualReviewActionRepository manualReviewActionRepository, OutboxWriter outboxWriter) {
    this.documentRepository = documentRepository;
    this.documentMapper = documentMapper;
    this.employeeRepository = employeeRepository;
    this.documentVersionService = documentVersionService;
    this.documentRouter = documentRouter;
    this.companyRepository = companyRepository;
    this.documentTextExtractor = documentTextExtractor;
    this.departmentRepository = departmentRepository;
    this.applicationEventPublisher = applicationEventPublisher;
    this.documentVersionRepository = documentVersionRepository;
    this.manualReviewActionRepository = manualReviewActionRepository;
    this.outboxWriter = outboxWriter;
  }

  @Override
  @Transactional(readOnly = true)
  public Page<DisplayDocumentDto> findAllByRoutedToDepartment(Long departmentId, Long companyId, Pageable pageable) {
    return documentRepository.findAllByRoutedToDepartment_IdAndCompany_IdOrderByUploadDateTime(departmentId, companyId, pageable)
            .map(documentMapper::toDto);
  }

  @Override
  @Transactional
  public Page<DisplayAdminDocumentDto> findAllByRoutedToDepartmentByAdmin(Long departmentId, Long companyId, Pageable pageable) {
    return documentRepository.findAllByRoutedToDepartment_IdAndCompany_IdOrderByUploadDateTime(departmentId, companyId, pageable)
            .map(documentMapper::toAdminDto);
  }

  @Override
  @Transactional(readOnly = true)
  public Page<DisplayDocumentDto> findAllByRoutedToEmployee(List<DocumentStatus> documentStatuses, Long employeeId, Long companyId, Pageable pageable) {

    Page<DocumentListRow> rows = documentRepository.findListRowsRoutedToEmployee(documentStatuses, employeeId, companyId, pageable);

    if (rows.isEmpty()) {
      return rows.map(row -> documentMapper.toDto(row, List.of()));
    }
    List<Long> documentIds = rows.map(DocumentListRow::documentId).getContent();
    Map<Long, List<String>> signatoriesByDocument = documentRepository.findSignatoryNames(documentIds).stream()
            .collect(Collectors.groupingBy(DocumentSignatoryName::documentId,
                    Collectors.mapping(name -> name.firstName() + " " + name.lastName(), Collectors.toList())));

    return rows.map(row -> documentMapper.toDto(row, signatoriesByDocument.getOrDefault(row.documentId(), List.of())));
  }

  @Override
  @Transactional(readOnly = true)
  public Page<DisplayDocumentDto> findAllUploadedByEmployee(List<DocumentStatus> documentStatuses, Long employeeId, Long companyId, Pageable pageable) {
    return documentRepository.findAllByDocumentStatusInAndUploadedByEmployee_IdAndCompany_IdOrderByUploadDateTime(documentStatuses, employeeId, companyId, pageable)
            .map(documentMapper::toDto);
  }

  @Override
  @Transactional(readOnly = true)
  public DisplayDocumentDto findAllWithVersions(Long documentId, Long companyId) {
    return documentRepository.findWithVersionsByIdAndCompany_Id(documentId, companyId)
            .map(documentMapper::toDto)
            .orElseThrow(() -> new DocumentNotFoundException("Document not found."));
  }

  @Override
  @Transactional(rollbackFor = Exception.class)
  public DisplayDocumentDto createDocumentAndDocumentVersion(CreateDocumentDto documentDto, MultipartFile file, Long uploaderId, Long companyId) throws IOException {

    if (file == null || file.isEmpty()) {
      throw new IOException("PDF file is required.");
    }

    if (uploaderId == null) {
      throw new IOException("Authenticated employee id is missing.");
    }

    Employee employee = employeeRepository.findByIdAndCompany_Id(uploaderId, companyId)
            .orElseThrow(() -> new EmployeeNotFoundException("Employee not found"));

    Company company = companyRepository.findById(companyId)
            .orElseThrow(() -> new CompanyNotFoundException("Company not found."));

    String title = documentDto.title() != null ? documentDto.title().trim() : null;

    if (title != null && documentRepository.existsByCompany_IdAndTitle(companyId, title)) {
      throw new DuplicateDocumentTitleException();
    }

    Document document = new Document();
    document.setCompany(company);
    document.setDocumentStatus(DocumentStatus.UPLOADED);
    document.setTitle(title);
    document.setUploadedByEmployee(employee);
    document.setUploadDateTime(LocalDateTime.now());
    documentRepository.save(document);

    CreateDocumentVersionDto versionDto = new CreateDocumentVersionDto(
            document.getId(),
            1,
            employee.getId(),
            document.getTitle(),
            "No made changes.",
            LocalDateTime.now(),
            file.getBytes()
    );

    DisplayDocumentVersionDto documentVersion = documentVersionService.createAndSaveADocumentVersion(versionDto, companyId);

    document.setCurrentDocumentVersion(documentVersionRepository.getReferenceById(documentVersion.versionId()));
    documentRepository.save(document);


    applicationEventPublisher.publishEvent(new DocumentActionRequestedEvent(
            document.getId(),
            document.getCurrentDocumentVersion().getId(),
            employee.getId(),
            ActionType.UPLOADED,
            null,
            DocumentStatus.UPLOADED,
            LocalDateTime.now()
    ));

    return documentMapper.toDto(document);
  }

  @Override
  @Transactional
  public DisplayDocumentDto routeDocument(Long documentId, Long employeeId, Long companyId) {

    Company company = companyRepository.findById(companyId)
            .orElseThrow(() -> new CompanyNotFoundException("Company not found"));

    String tenantKey = company.getCode();

    Document document = documentRepository.findByIdAndCompany_Id(documentId, companyId)
            .orElseThrow(() -> new DocumentNotFoundException("Document not found."));

    if (document.getDocumentStatus() != DocumentStatus.UPLOADED) {
      throw new InvalidDocumentStateException("Only uploaded documents can be routed");
    }

    DocumentStatus fromStatus = document.getDocumentStatus();

    DocumentVersion documentVersion = document.getCurrentDocumentVersion();
    if (documentVersion == null || documentVersion.getId() == null) {
      throw new DocumentVersionNotFoundException("No current version to route.");
    }

    byte[] bytes = documentVersion.getFileData();
    if (bytes == null || bytes.length == 0) {
      throw new DocumentVersionNotFoundException("No file to route.");
    }

    TitleAndBody textData = documentTextExtractor.extractTitleAndBody(documentVersion.getFileData());
    RoutingDecision routingDecision = documentRouter.route(tenantKey, textData);

    if (routingDecision.winner() != null) {

      Department department = departmentRepository.findByDepartmentKeyAndCompany_Id(routingDecision.winner(), companyId)
              .orElseThrow(() -> new DepartmentNotFoundException("Department not found."));

      Set<Employee> signatories = employeeRepository.findAllByCompany_IdAndDepartment_IdAndType(companyId, department.getId(), EmployeeType.SIGNATORY);

      document.setRoutedToEmployees(signatories);
      document.setRoutedToDepartment(department);
      document.setDocumentStatus(DocumentStatus.ROUTED);
      documentRepository.save(document);

      applicationEventPublisher.publishEvent(new DocumentActionRequestedEvent(
              document.getId(),
              document.getCurrentDocumentVersion().getId(),
              employeeId,
              ActionType.ROUTED,
              fromStatus,
              DocumentStatus.ROUTED,
              LocalDateTime.now()
      ));

    } else {

      document.setRoutedToDepartment(null);
      document.getRoutedToEmployees().clear();
      document.setDocumentStatus(DocumentStatus.FAILED_ROUTING);
      document.setSuggestedDepartments(routingDecision.selectedDepartments());
      documentRepository.save(document);

      applicationEventPublisher.publishEvent(new DocumentActionRequestedEvent(
              document.getId(),
              documentVersion.getId(),
              employeeId,
              ActionType.FAILED_ROUTING,
              fromStatus,
              DocumentStatus.FAILED_ROUTING,
              LocalDateTime.now()
      ));

    }

    return documentMapper.toDto(document);
  }

  @Transactional
  @Override
  public DisplayDocumentDto manualRouteDocument(Long documentId, Long employeeId, Long companyId, String departmentKey) {

    Document document = documentRepository.findByIdAndCompany_Id(documentId, companyId)
            .orElseThrow(() -> new DocumentNotFoundException("Document not found."));

    DocumentVersion documentVersion = documentVersionRepository.findByIdAndDocument_Company_Id(document.getCurrentDocumentVersion().getId(), companyId)
            .orElseThrow(() -> new DocumentVersionNotFoundException("Document Version not found."));

    Company company = companyRepository.findById(companyId)
            .orElseThrow(() -> new CompanyNotFoundException("Company not found."));

    TitleAndBody textData = documentTextExtractor.extractTitleAndBody(documentVersion.getFileData());

    if (document.getDocumentStatus() != DocumentStatus.FAILED_ROUTING) {
      throw new InvalidDocumentStateException("Only failed routing documents can be manually routed");
    }

    DocumentStatus fromStatus = document.getDocumentStatus();

    Department department = departmentRepository.findByDepartmentKeyAndCompany_Id(departmentKey, companyId)
            .orElseThrow(() -> new DepartmentNotFoundException("Department not found"));

    Set<Employee> signatories = employeeRepository.findAllByCompany_IdAndDepartment_IdAndType(companyId, department.getId(), EmployeeType.SIGNATORY);

    document.setRoutedToEmployees(signatories);
    document.setRoutedToDepartment(department);
    document.setSuggestedDepartments(null);
    document.setDocumentStatus(DocumentStatus.ROUTED);
    documentRepository.save(document);

    ManualReviewAction manualReviewAction = new ManualReviewAction();
    manualReviewAction.setDocumentTitle(textData.title());
    manualReviewAction.setDocumentText(textData.body());
    manualReviewAction.setManualChosenDepartment(department);
    manualReviewAction.setTimestamp(LocalDateTime.now());
    manualReviewAction.setCompany(company);
    manualReviewActionRepository.save(manualReviewAction);

    applicationEventPublisher.publishEvent(new DocumentActionRequestedEvent(
            document.getId(),
            document.getCurrentDocumentVersion().getId(),
            employeeId,
            ActionType.ROUTED,
            fromStatus,
            DocumentStatus.ROUTED,
            LocalDateTime.now()
    ));

    return documentMapper.toDto(document);
  }

  @Override
  @Transactional
  public void approveDocument(Long documentId, Long employeeId, Long companyId) {

    Document document = documentRepository.findByIdAndCompany_Id(documentId, companyId)
            .orElseThrow(() -> new DocumentNotFoundException("Document not found."));

    Employee employee = employeeRepository.findByIdAndCompany_Id(employeeId, companyId)
            .orElseThrow(() -> new EmployeeNotFoundException("Employee not found."));

    requireDecidable(document, employee);

    DocumentStatus from = document.getDocumentStatus();
    document.setDocumentStatus(DocumentStatus.APPROVED);
    documentRepository.save(document);
    outboxWriter.documentDecided(documentId, companyId, employeeId, DocumentStatus.APPROVED);

    applicationEventPublisher.publishEvent(new DocumentActionRequestedEvent(
            document.getId(),
            document.getCurrentDocumentVersion().getId(),
            employee.getId(),
            ActionType.APPROVED,
            from,
            DocumentStatus.APPROVED,
            LocalDateTime.now()
    ));
  }

  @Override
  @Transactional
  public void rejectDocument(Long documentId, Long employeeId, Long companyId) {

    Document document = documentRepository.findByIdAndCompany_Id(documentId, companyId)
            .orElseThrow(() -> new DocumentNotFoundException("Document not found."));

    Employee employee = employeeRepository.findByIdAndCompany_Id(employeeId, companyId)
            .orElseThrow(() -> new EmployeeNotFoundException("Employee not found."));

    requireDecidable(document, employee);

    DocumentStatus from = document.getDocumentStatus();
    document.setDocumentStatus(DocumentStatus.REJECTED);
    documentRepository.save(document);
    outboxWriter.documentDecided(documentId, companyId, employeeId, DocumentStatus.REJECTED);

    applicationEventPublisher.publishEvent(new DocumentActionRequestedEvent(
            document.getId(),
            document.getCurrentDocumentVersion().getId(),
            employee.getId(),
            ActionType.REJECTED,
            from,
            DocumentStatus.REJECTED,
            LocalDateTime.now()
    ));
  }

  /**
   * Checks that the employee may approve or reject the document and that it is still waiting for a decision.
   *
   * @throws AccessDeniedException           if the employee is not a signatory
   * @throws DocumentAlreadyDecidedException if the document was already approved or rejected
   * @throws InvalidDocumentStateException   if the document is in any other state than ROUTED
   */
  private static void requireDecidable(Document document, Employee employee) {

    if (employee.getType() != EmployeeType.SIGNATORY) {
      throw new AccessDeniedException("Only signatories can approve or reject documents.");
    }

    DocumentStatus status = document.getDocumentStatus();

    if (status == DocumentStatus.APPROVED || status == DocumentStatus.REJECTED) {
      throw new DocumentAlreadyDecidedException("This document was already " + status.name().toLowerCase() + ".");
    }

    if (status != DocumentStatus.ROUTED) {
      throw new InvalidDocumentStateException("Only routed documents can be approved or rejected.");
    }
  }

}
