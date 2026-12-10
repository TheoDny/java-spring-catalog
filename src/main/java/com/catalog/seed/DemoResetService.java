package com.catalog.seed;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.catalog.common.error.ErrorCode;
import com.catalog.common.error.Errors;
import com.catalog.config.AppProperties;
import com.catalog.identity.AdminBootstrap;
import com.catalog.storage.Media;
import com.catalog.storage.MediaRepository;

import jakarta.persistence.EntityManager;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;

@Service
@ConditionalOnProperty(prefix = "app.seed", name = "demo", havingValue = "true")
public class DemoResetService {

    private static final Logger log = LoggerFactory.getLogger(DemoResetService.class);

    private final AppProperties properties;
    private final EntityManager entityManager;
    private final MediaRepository media;
    private final S3Client s3Client;
    private final AdminBootstrap adminBootstrap;
    private final DemoSeeder seeder;

    public DemoResetService(
            AppProperties properties,
            EntityManager entityManager,
            MediaRepository media,
            S3Client s3Client,
            AdminBootstrap adminBootstrap,
            DemoSeeder seeder) {
        this.properties = properties;
        this.entityManager = entityManager;
        this.media = media;
        this.s3Client = s3Client;
        this.adminBootstrap = adminBootstrap;
        this.seeder = seeder;
    }

    /**
     * Truncates application tables, restores Admin + demo seed, then deletes leftover S3 objects.
     */
    @Transactional
    public void reset() {
        String password = properties.seed().password();
        if (password == null || password.isBlank() || password.length() < 8) {
            throw Errors.of(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    ErrorCode.INTERNAL,
                    "Demo seed password is not configured.");
        }
        List<MediaRef> leftover = snapshotMedia();
        truncateApplicationTables();
        adminBootstrap.ensureAdmin();
        seeder.seedNow();
        deleteLeftoverObjects(leftover);
        log.info("Demo dataset reset complete");
    }

    private List<MediaRef> snapshotMedia() {
        List<MediaRef> leftover = new ArrayList<>();
        for (Media row : media.findAll()) {
            leftover.add(new MediaRef(row.getBucket(), row.getObjectKey()));
        }
        return leftover;
    }

    private void truncateApplicationTables() {
        @SuppressWarnings("unchecked")
        List<String> tables = entityManager
                .createNativeQuery(
                        "select tablename from pg_tables where schemaname = 'public' and tablename <> 'flyway_schema_history'")
                .getResultList()
                .stream()
                .map(Object::toString)
                .toList();
        if (tables.isEmpty()) {
            return;
        }
        String joined = tables.stream()
                .map(name -> "\"" + name.replace("\"", "\"\"") + "\"")
                .reduce((a, b) -> a + ", " + b)
                .orElseThrow();
        entityManager.createNativeQuery("truncate table " + joined + " restart identity cascade").executeUpdate();
        entityManager.createNativeQuery("insert into homepage_settings (id) values (true)").executeUpdate();
        entityManager.createNativeQuery("alter sequence sale_order_ref_seq restart with 1").executeUpdate();
        entityManager.createNativeQuery("alter sequence delivery_ref_seq restart with 1").executeUpdate();
        entityManager.createNativeQuery("alter sequence restock_ref_seq restart with 1").executeUpdate();
        entityManager.flush();
        entityManager.clear();
    }

    private void deleteLeftoverObjects(List<MediaRef> leftover) {
        for (MediaRef ref : leftover) {
            try {
                s3Client.deleteObject(DeleteObjectRequest.builder()
                        .bucket(ref.bucket())
                        .key(ref.objectKey())
                        .build());
            } catch (RuntimeException ex) {
                log.warn("Could not delete leftover demo object {}/{}", ref.bucket(), ref.objectKey(), ex);
            }
        }
    }

    private record MediaRef(String bucket, String objectKey) {
    }
}
