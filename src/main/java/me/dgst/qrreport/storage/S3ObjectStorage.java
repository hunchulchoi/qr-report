package me.dgst.qrreport.storage;

import java.io.InputStream;
import java.net.URI;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

@Component
@Profile("!e2e")
public class S3ObjectStorage implements ObjectStorage {

    private final String bucket;
    private final S3Client s3Client;
    private final S3Presigner s3Presigner;

    public S3ObjectStorage(
            @Value("${S3_ENDPOINT:}") String endpoint,
            @Value("${S3_PUBLIC_URL:}") String publicUrl,
            @Value("${S3_BUCKET:qr-report}") String bucket,
            @Value("${S3_ACCESS_KEY_ID:}") String accessKeyId,
            @Value("${S3_SECRET_ACCESS_KEY:}") String secretAccessKey,
            @Value("${S3_REGION:ap-northeast-2}") String region,
            @Value("${S3_FORCE_PATH_STYLE:false}") boolean forcePathStyle) {
        this.bucket = bucket;
        AwsCredentialsProvider credentialsProvider = credentialsProvider(accessKeyId, secretAccessKey);
        S3Configuration s3Configuration = S3Configuration.builder().pathStyleAccessEnabled(forcePathStyle).build();
        var clientBuilder = S3Client.builder()
                .region(Region.of(region))
                .credentialsProvider(credentialsProvider)
                .serviceConfiguration(s3Configuration);
        var presignerBuilder = S3Presigner.builder()
                .region(Region.of(region))
                .credentialsProvider(credentialsProvider)
                .serviceConfiguration(s3Configuration);
        if (!endpoint.isBlank()) {
            clientBuilder.endpointOverride(URI.create(endpoint));
        }
        String presigningEndpoint = publicUrl.isBlank() ? endpoint : publicUrl;
        if (!presigningEndpoint.isBlank()) {
            presignerBuilder.endpointOverride(URI.create(presigningEndpoint));
        }
        this.s3Client = clientBuilder.build();
        this.s3Presigner = presignerBuilder.build();
    }

    @Override
    public StoredObject put(String key, InputStream input, long size, String contentType) {
        s3Client.putObject(PutObjectRequest.builder()
                        .bucket(bucket)
                        .key(key)
                        .contentType(contentType)
                        .build(),
                RequestBody.fromInputStream(input, size));
        return new StoredObject(key, size, contentType);
    }

    @Override
    public URI presignGet(String key, Duration ttl) {
        return URI.create(s3Presigner.presignGetObject(GetObjectPresignRequest.builder()
                        .signatureDuration(ttl)
                        .getObjectRequest(GetObjectRequest.builder().bucket(bucket).key(key).build())
                        .build())
                .url()
                .toExternalForm());
    }

    @Override
    public void delete(String key) {
        s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(key).build());
    }

    private AwsCredentialsProvider credentialsProvider(String accessKeyId, String secretAccessKey) {
        if (accessKeyId.isBlank() || secretAccessKey.isBlank()) {
            return DefaultCredentialsProvider.create();
        }
        return StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKeyId, secretAccessKey));
    }
}
