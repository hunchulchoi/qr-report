package me.dgst.qrreport.storage;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Duration;

import org.junit.jupiter.api.Test;

class S3ObjectStorageTest {

    @Test
    void presignedDownloadUsesTheConfiguredPublicEndpoint() {
        S3ObjectStorage storage = new S3ObjectStorage(
                "http://minio:9000",
                "https://files.example.test",
                "reports",
                "test-access-key",
                "test-secret-key",
                "us-east-1",
                true);

        URI signedUrl = storage.presignGet("reports/123/report.pdf", Duration.ofMinutes(5));

        assertThat(signedUrl.getHost()).isEqualTo("files.example.test");
        assertThat(signedUrl.getPath()).isEqualTo("/reports/reports/123/report.pdf");
        assertThat(signedUrl.getQuery()).contains("X-Amz-Signature=");
    }
}
