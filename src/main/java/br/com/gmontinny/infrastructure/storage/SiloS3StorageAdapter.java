package br.com.gmontinny.infrastructure.storage;

import br.com.gmontinny.application.storage.ArquivoStoragePort;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.*;

import java.net.URI;
import java.util.Optional;

@Component
@EnableConfigurationProperties(SiloStorageProperties.class)
@ConditionalOnProperty(prefix = "storage.silo", name = "enabled", havingValue = "true")
public class SiloS3StorageAdapter implements ArquivoStoragePort {

    private static final Logger log = LoggerFactory.getLogger(SiloS3StorageAdapter.class);

    private final S3Client s3Client;
    private final String bucket;

    public SiloS3StorageAdapter(SiloStorageProperties props) {
        this.bucket = props.getBucket();
        this.s3Client = S3Client.builder()
                .endpointOverride(URI.create(props.getEndpoint()))
                .region(Region.of(props.getRegion()))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(props.getAccessKey(), props.getSecretKey())))
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(true)
                        .build())
                .build();
    }

    @PostConstruct
    void ensureBucketExists() {
        try {
            s3Client.headBucket(HeadBucketRequest.builder().bucket(bucket).build());
            log.info("Silo S3 bucket '{}' verificado com sucesso.", bucket);
        } catch (NoSuchBucketException e) {
            s3Client.createBucket(CreateBucketRequest.builder().bucket(bucket).build());
            log.info("Silo S3 bucket '{}' criado automaticamente.", bucket);
        } catch (S3Exception e) {
            if (e.statusCode() == 404) {
                s3Client.createBucket(CreateBucketRequest.builder().bucket(bucket).build());
                log.info("Silo S3 bucket '{}' criado automaticamente (404).", bucket);
            } else {
                throw new IllegalStateException("Falha ao verificar bucket Silo '" + bucket + "': " + e.getMessage(), e);
            }
        }
    }

    @PreDestroy
    void close() {
        s3Client.close();
    }

    @Override
    public void putObject(String objectKey, byte[] content, String contentType) {
        s3Client.putObject(
                PutObjectRequest.builder()
                        .bucket(bucket)
                        .key(objectKey)
                        .contentType(contentType)
                        .contentLength((long) content.length)
                        .build(),
                RequestBody.fromBytes(content));
    }

    @Override
    public Optional<StoredObject> getObject(String objectKey) {
        try {
            ResponseBytes<GetObjectResponse> resp = s3Client.getObjectAsBytes(
                    GetObjectRequest.builder()
                            .bucket(bucket)
                            .key(objectKey)
                            .build());
            GetObjectResponse meta = resp.response();
            byte[] bytes = resp.asByteArray();
            String eTag = meta.eTag() != null ? meta.eTag().replace("\"", "") : null;
            return Optional.of(new StoredObject(
                    bytes,
                    meta.contentType() != null ? meta.contentType() : "application/octet-stream",
                    bytes.length,
                    eTag));
        } catch (NoSuchKeyException e) {
            return Optional.empty();
        } catch (S3Exception e) {
            if (e.statusCode() == 404) {
                return Optional.empty();
            }
            throw e;
        }
    }

    @Override
    public void deleteObject(String objectKey) {
        s3Client.deleteObject(DeleteObjectRequest.builder()
                .bucket(bucket)
                .key(objectKey)
                .build());
    }

    @Override
    public boolean exists(String objectKey) {
        try {
            s3Client.headObject(HeadObjectRequest.builder()
                    .bucket(bucket)
                    .key(objectKey)
                    .build());
            return true;
        } catch (NoSuchKeyException e) {
            return false;
        } catch (S3Exception e) {
            if (e.statusCode() == 404) {
                return false;
            }
            throw e;
        }
    }
}
