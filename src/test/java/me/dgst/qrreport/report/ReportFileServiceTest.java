package me.dgst.qrreport.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.InputStream;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import jakarta.servlet.MultipartConfigElement;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import me.dgst.qrreport.auth.AppUserPrincipal;
import me.dgst.qrreport.auth.UserRole;
import me.dgst.qrreport.audit.AuditService;
import me.dgst.qrreport.storage.ObjectStorage;
import me.dgst.qrreport.storage.StoredObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@Testcontainers
@Import(ReportFileServiceTest.FakeStorageConfiguration.class)
class ReportFileServiceTest {

    private static final byte[] PDF = "%PDF-1.7\nreport".getBytes();

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("qr_report_file_test")
            .withUsername("qr_report_file_test")
            .withPassword("qr_report_file_test");

    @Autowired
    private ReportFileService reportFileService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @PersistenceContext
    private EntityManager entityManager;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MultipartConfigElement multipartConfig;

    @Autowired
    private HandlerExceptionResolver handlerExceptionResolver;

    @Autowired
    private RecordingObjectStorage objectStorage;

    @MockBean
    private AuditService auditService;

    private UUID organizationA;
    private UUID organizationB;
    private UUID reportA;

    @BeforeEach
    void setUpReports() {
        objectStorage.reset();
        organizationA = createOrganization("Organization A");
        organizationB = createOrganization("Organization B");
        reportA = insertReport(organizationA, "A-100");
    }

    @Test
    void uploadRejectsANonPdfContentType() {
        MockMultipartFile file = new MockMultipartFile("file", "report.pdf", "text/plain", PDF);

        assertThatThrownBy(() -> reportFileService.upload(reportA, file, admin()))
                .isInstanceOf(ReportFileValidationException.class)
                .hasMessage("PDF 파일만 올릴 수 있습니다.");
        assertThat(fileCount()).isZero();
        assertThat(objectStorage.putKeys).isEmpty();
    }

    @Test
    void multipartConfigurationAllowsAThirtyMebibytePdfWithRequestOverhead() throws Exception {
        byte[] maximumPdf = new byte[(int) ReportFileService.MAX_FILE_SIZE];
        System.arraycopy(PDF, 0, maximumPdf, 0, PDF.length);
        MockMultipartFile file = new MockMultipartFile("file", "report.pdf", "application/pdf", maximumPdf);

        assertThat(multipartConfig.getMaxFileSize()).isGreaterThanOrEqualTo(ReportFileService.MAX_FILE_SIZE);
        assertThat(multipartConfig.getMaxRequestSize()).isGreaterThan(ReportFileService.MAX_FILE_SIZE);
        mockMvc.perform(multipart("/admin/reports/{reportId}/file", reportA)
                        .file(file)
                        .with(user(admin()))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void servletMultipartLimitReturnsASafeActionablePayloadTooLargeResponse() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        handlerExceptionResolver.resolveException(
                new MockHttpServletRequest("POST", "/admin/reports/00000000-0000-0000-0000-000000000001/file"),
                response,
                null,
                new MaxUploadSizeExceededException(ReportFileService.MAX_FILE_SIZE));

        assertThat(response.getStatus()).isEqualTo(413);
        assertThat(response.getContentType()).isEqualTo("text/html;charset=UTF-8");
        assertThat(response.getContentAsString()).isEqualTo("올린 파일이 너무 큽니다. PDF는 30MB 이하만 올릴 수 있습니다.");
    }

    @Test
    void uploadRejectsEmptyFiles() {
        MockMultipartFile file = new MockMultipartFile("file", "report.pdf", "application/pdf", new byte[0]);

        assertThatThrownBy(() -> reportFileService.upload(reportA, file, admin()))
                .isInstanceOf(ReportFileValidationException.class)
                .hasMessage("PDF 파일을 선택해 주세요.");
        assertThat(fileCount()).isZero();
        assertThat(objectStorage.putKeys).isEmpty();
    }

    @Test
    void uploadRejectsFilesLargerThanThirtyMebibytes() {
        byte[] oversized = new byte[30 * 1024 * 1024 + 1];
        System.arraycopy(PDF, 0, oversized, 0, PDF.length);
        MockMultipartFile file = new MockMultipartFile("file", "report.pdf", "application/pdf", oversized);

        assertThatThrownBy(() -> reportFileService.upload(reportA, file, admin()))
                .isInstanceOf(ReportFileValidationException.class)
                .hasMessage("PDF는 30MB 이하만 올릴 수 있습니다.");
        assertThat(fileCount()).isZero();
        assertThat(objectStorage.putKeys).isEmpty();
    }

    @Test
    void uploadRequiresThePdfFileSignature() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "report.pdf", "application/pdf", "not a PDF".getBytes());

        assertThatThrownBy(() -> reportFileService.upload(reportA, file, admin()))
                .isInstanceOf(ReportFileValidationException.class)
                .hasMessage("올린 파일이 PDF가 아닙니다.");
        assertThat(fileCount()).isZero();
        assertThat(objectStorage.putKeys).isEmpty();
    }

    @Test
    void uploadStoresPdfUnderANewOpaqueVersionedKeyAndInactivatesThePriorVersion() {
        reportFileService.upload(reportA, pdf("first.pdf"), admin());
        reportFileService.upload(reportA, pdf("second.pdf"), admin());

        List<StoredFileRow> files = jdbcTemplate.query("""
                        SELECT object_key, original_filename, version, status
                        FROM report_files WHERE report_id = ? ORDER BY version
                        """,
                (resultSet, rowNum) -> new StoredFileRow(
                        resultSet.getString("object_key"),
                        resultSet.getString("original_filename"),
                        resultSet.getInt("version"),
                        resultSet.getString("status")),
                reportA);

        assertThat(files).containsExactly(
                new StoredFileRow(files.get(0).objectKey(), "first.pdf", 1, "INACTIVE"),
                new StoredFileRow(files.get(1).objectKey(), "second.pdf", 2, "ACTIVE"));
        assertThat(files).allSatisfy(file -> assertThat(file.objectKey())
                .matches("reports/" + reportA + "/[0-9a-f-]{36}\\.pdf")
                .doesNotContain(file.originalFilename()));
        assertThat(files.get(0).objectKey()).isNotEqualTo(files.get(1).objectKey());
    }

    @Test
    void clientCannotDownloadAnotherOrganizationsFile() {
        reportFileService.upload(reportA, pdf("report.pdf"), admin());

        assertThatThrownBy(() -> reportFileService.download(reportA, clientFor(organizationB)))
                .isInstanceOf(ReportFileNotFoundException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"DRAFT", "INACTIVE"})
    void clientCannotDownloadADraftOrInactiveReport(String reportStatus) {
        reportFileService.upload(reportA, pdf("report.pdf"), admin());
        jdbcTemplate.update("UPDATE reports SET status = ? WHERE id = ?", reportStatus, reportA);
        entityManager.clear();

        assertThatThrownBy(() -> reportFileService.download(reportA, clientFor(organizationA)))
                .isInstanceOf(ReportFileNotFoundException.class);
    }

    @Test
    void inactiveOrganizationClientCannotUseTheGenericDownloadRoute() throws Exception {
        reportFileService.upload(reportA, pdf("report.pdf"), admin());
        jdbcTemplate.update("UPDATE organizations SET status = 'INACTIVE' WHERE id = ?", organizationA);

        mockMvc.perform(get("/reports/{reportId}/file", reportA).with(user(clientFor(organizationA))))
                .andExpect(status().isForbidden());
    }

    @Test
    void uploadRemovesTheObjectWhenTheDatabaseWriteFails() {
        MockMultipartFile file = pdf("a".repeat(1025) + ".pdf");

        assertThatThrownBy(() -> reportFileService.upload(reportA, file, admin()))
                .isInstanceOf(RuntimeException.class);

        assertThat(objectStorage.deletedKeys).containsExactly(objectStorage.putKeys.getFirst());
    }

    @Test
    void adminCanDownloadAnyOrganizationsActiveFileWithAFiveMinuteSignedUrl() {
        reportFileService.upload(reportA, pdf("report.pdf"), admin());

        URI download = reportFileService.download(reportA, admin());

        assertThat(download).isEqualTo(URI.create("https://storage.example.test/signed-download"));
        assertThat(objectStorage.presignRequests).containsExactly(new PresignRequest(
                objectStorage.putKeys.getFirst(), Duration.ofMinutes(5)));
    }

    @Test
    void downloadStillReturnsTheSignedUrlWhenAuditPersistenceFails() {
        reportFileService.upload(reportA, pdf("report.pdf"), admin());
        doThrow(new RuntimeException("audit database unavailable"))
                .when(auditService).recordAs(any(), any(), any(), any(), any());

        assertThat(reportFileService.download(reportA, admin()))
                .isEqualTo(URI.create("https://storage.example.test/signed-download"));
    }

    @Test
    void uploadStillCompletesWhenAuditPersistenceFails() {
        doThrow(new RuntimeException("audit database unavailable"))
                .when(auditService).recordAs(any(), any(), any(), any(), any());

        reportFileService.upload(reportA, pdf("report.pdf"), admin());

        assertThat(fileCount()).isEqualTo(1);
        assertThat(objectStorage.putKeys).hasSize(1);
    }

    private MockMultipartFile pdf(String filename) {
        return new MockMultipartFile("file", filename, "application/pdf", PDF);
    }

    private UUID createOrganization(String name) {
        UUID organizationId = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO organizations (id, name) VALUES (?, ?)", organizationId, name);
        return organizationId;
    }

    private UUID insertReport(UUID organizationId, String reportNumber) {
        UUID reportId = UUID.randomUUID();
        jdbcTemplate.update("""
                        INSERT INTO reports (id, organization_id, report_number, product_name, test_name, status)
                        VALUES (?, ?, ?, 'Product', 'Test', 'ACTIVE')
                        """,
                reportId, organizationId, reportNumber);
        return reportId;
    }

    private int fileCount() {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM report_files", Integer.class);
    }

    private AppUserPrincipal admin() {
        return new AppUserPrincipal(UUID.randomUUID(), null, "admin@example.com", UserRole.ADMIN);
    }

    private AppUserPrincipal clientFor(UUID organizationId) {
        return new AppUserPrincipal(UUID.randomUUID(), organizationId, "client@example.com", UserRole.CLIENT);
    }

    record StoredFileRow(String objectKey, String originalFilename, int version, String status) {
    }

    record PresignRequest(String key, Duration ttl) {
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FakeStorageConfiguration {

        @Bean
        @Primary
        RecordingObjectStorage objectStorage() {
            return new RecordingObjectStorage();
        }
    }

    static class RecordingObjectStorage implements ObjectStorage {

        private final List<String> putKeys = new ArrayList<>();
        private final List<PresignRequest> presignRequests = new ArrayList<>();
        private final List<String> deletedKeys = new ArrayList<>();

        void reset() {
            putKeys.clear();
            presignRequests.clear();
            deletedKeys.clear();
        }

        @Override
        public StoredObject put(String key, InputStream input, long size, String contentType) {
            putKeys.add(key);
            return new StoredObject(key, size, contentType);
        }

        @Override
        public URI presignGet(String key, Duration ttl) {
            presignRequests.add(new PresignRequest(key, ttl));
            return URI.create("https://storage.example.test/signed-download");
        }

        @Override
        public void delete(String key) {
            deletedKeys.add(key);
        }
    }
}
