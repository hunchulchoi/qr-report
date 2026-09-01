package me.dgst.qrreport.config;

import java.io.InputStream;
import java.net.URI;
import java.time.Duration;
import java.time.LocalDate;
import java.util.UUID;

import me.dgst.qrreport.storage.ObjectStorage;
import me.dgst.qrreport.storage.StoredObject;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Local browser-test support; it is only active with the explicit e2e profile. */
@Configuration(proxyBeanMethods = false)
@Profile("e2e")
public class E2eTestConfiguration {

    @Bean
    ObjectStorage e2eObjectStorage() {
        return new ObjectStorage() {
            @Override
            public StoredObject put(String key, InputStream input, long size, String contentType) {
                return new StoredObject(key, size, contentType);
            }

            @Override
            public URI presignGet(String key, Duration ttl) {
                return URI.create("https://storage.example.test/" + key);
            }

            @Override
            public void delete(String key) {
            }
        };
    }

    @Bean
    ApplicationRunner e2eAdminSeeder(
            Environment environment,
            JdbcTemplate jdbcTemplate,
            PasswordEncoder passwordEncoder) {
        return arguments -> {
            String email = environment.getRequiredProperty("E2E_ADMIN_EMAIL");
            String password = environment.getRequiredProperty("E2E_ADMIN_PASSWORD");
            Integer existing = jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM users WHERE lower(email) = lower(?)", Integer.class, email);
            if (existing != null && existing > 0) {
                seedOptionalBrowserFixtures(environment, jdbcTemplate, passwordEncoder);
                return;
            }
            jdbcTemplate.update("""
                            INSERT INTO users (id, email, password_hash, display_name, role, status)
                            VALUES (?, ?, ?, 'E2E administrator', 'ADMIN', 'ACTIVE')
                            """,
                    UUID.randomUUID(), email, passwordEncoder.encode(password));
            seedOptionalBrowserFixtures(environment, jdbcTemplate, passwordEncoder);
        };
    }

    private void seedOptionalBrowserFixtures(Environment environment, JdbcTemplate jdbcTemplate, PasswordEncoder passwordEncoder) {
        String clientAEmail = environment.getProperty("E2E_CLIENT_A_EMAIL");
        if (clientAEmail == null) {
            return;
        }
        String clientAPassword = required(environment, "E2E_CLIENT_A_PASSWORD");
        String clientBEmail = required(environment, "E2E_CLIENT_B_EMAIL");
        String clientBPassword = required(environment, "E2E_CLIENT_B_PASSWORD");
        UUID reportA = UUID.fromString(required(environment, "E2E_CLIENT_A_REPORT_ID"));
        UUID reportB = UUID.fromString(required(environment, "E2E_CLIENT_B_REPORT_ID"));
        String reportANumber = required(environment, "E2E_CLIENT_A_REPORT_NUMBER");
        String reportBNumber = required(environment, "E2E_CLIENT_B_REPORT_NUMBER");
        String publicToken = required(environment, "E2E_PUBLIC_TOKEN");
        String inactiveToken = required(environment, "E2E_INACTIVE_PUBLIC_TOKEN");
        UUID organizationA = UUID.randomUUID();
        UUID organizationB = UUID.randomUUID();
        UUID clientA = UUID.randomUUID();
        UUID clientB = UUID.randomUUID();
        UUID inactiveReport = UUID.randomUUID();

        jdbcTemplate.update("INSERT INTO organizations (id, name) VALUES (?, 'E2E Client A')", organizationA);
        jdbcTemplate.update("INSERT INTO organizations (id, name) VALUES (?, 'E2E Client B')", organizationB);
        jdbcTemplate.update("""
                        INSERT INTO users (id, organization_id, email, password_hash, display_name, role, status)
                        VALUES (?, ?, ?, ?, 'E2E Client A', 'CLIENT', 'ACTIVE')
                        """, clientA, organizationA, clientAEmail, passwordEncoder.encode(clientAPassword));
        jdbcTemplate.update("""
                        INSERT INTO users (id, organization_id, email, password_hash, display_name, role, status)
                        VALUES (?, ?, ?, ?, 'E2E Client B', 'CLIENT', 'ACTIVE')
                        """, clientB, organizationB, clientBEmail, passwordEncoder.encode(clientBPassword));
        insertReport(jdbcTemplate, reportA, organizationA, reportANumber, true);
        insertReport(jdbcTemplate, reportB, organizationB, reportBNumber, false);
        insertReport(jdbcTemplate, inactiveReport, organizationA, "E2E-INACTIVE", false);
        jdbcTemplate.update("""
                        INSERT INTO report_files (id, report_id, object_key, original_filename, content_type, size_bytes, version, status)
                        VALUES (?, ?, 'reports/e2e-public.pdf', 'report.pdf', 'application/pdf', 12, 1, 'ACTIVE')
                        """, UUID.randomUUID(), reportA);
        jdbcTemplate.update("""
                        INSERT INTO qr_codes (id, report_id, public_token, status, issued_by)
                        VALUES (?, ?, ?, 'ACTIVE', ?)
                        """, UUID.randomUUID(), reportA, publicToken, clientA);
        jdbcTemplate.update("""
                        INSERT INTO qr_codes (id, report_id, public_token, status, issued_by)
                        VALUES (?, ?, ?, 'INACTIVE', ?)
                        """, UUID.randomUUID(), inactiveReport, inactiveToken, clientA);
    }

    private void insertReport(JdbcTemplate jdbcTemplate, UUID reportId, UUID organizationId, String reportNumber, boolean publicPdfEnabled) {
        jdbcTemplate.update("""
                        INSERT INTO reports (id, organization_id, report_number, product_name, test_name, test_date, result_summary, status, public_pdf_enabled)
                        VALUES (?, ?, ?, 'E2E public product', 'E2E safety test', ?, 'E2E public summary', 'ACTIVE', ?)
                        """, reportId, organizationId, reportNumber, LocalDate.of(2026, 8, 28), publicPdfEnabled);
    }

    private String required(Environment environment, String name) {
        return environment.getRequiredProperty(name);
    }
}
