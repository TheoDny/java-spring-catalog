package com.catalog.seed;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Locale;
import java.util.Objects;

import javax.imageio.ImageIO;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import com.catalog.common.Ids;
import com.catalog.config.AppProperties;
import com.catalog.storage.Media;
import com.catalog.storage.MediaRepository;
import com.catalog.storage.MediaVisibility;

import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

@Component
@ConditionalOnProperty(prefix = "app.seed", name = "demo", havingValue = "true")
class DemoMediaFactory {

    private static final String CLASSPATH_DIR = "seed/images/";

    private final S3Client s3Client;
    private final MediaRepository media;
    private final AppProperties properties;

    DemoMediaFactory(S3Client s3Client, MediaRepository media, AppProperties properties) {
        this.s3Client = s3Client;
        this.media = media;
        this.properties = properties;
    }

    /**
     * Uploads a packaged JPEG from {@code seed/images/} to the public bucket.
     */
    Media publicJpeg(String filename) {
        byte[] bytes = readClasspath(filename);
        BufferedImage decoded = decode(bytes, filename);
        String contentType = "image/jpeg";
        String key = Ids.v7() + extension(filename);
        String bucket = properties.s3().bucketPublic();
        s3Client.putObject(
                PutObjectRequest.builder()
                        .bucket(bucket)
                        .key(key)
                        .contentType(contentType)
                        .build(),
                RequestBody.fromBytes(bytes));
        Media row = new Media();
        row.setBucket(bucket);
        row.setObjectKey(key);
        row.setVisibility(MediaVisibility.PUBLIC);
        row.setContentType(contentType);
        row.setByteSize(bytes.length);
        row.setWidth(decoded.getWidth());
        row.setHeight(decoded.getHeight());
        return media.save(row);
    }

    private static byte[] readClasspath(String filename) {
        ClassPathResource resource = new ClassPathResource(CLASSPATH_DIR + filename);
        try (InputStream in = resource.getInputStream()) {
            return in.readAllBytes();
        } catch (IOException ex) {
            throw new UncheckedIOException("Missing demo seed image: " + filename, ex);
        }
    }

    private static BufferedImage decode(byte[] bytes, String filename) {
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
            return Objects.requireNonNull(image, "Could not decode seed image: " + filename);
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not decode seed image: " + filename, ex);
        }
    }

    private static String extension(String filename) {
        int dot = filename.lastIndexOf('.');
        if (dot < 0) {
            return ".jpg";
        }
        return filename.substring(dot).toLowerCase(Locale.ROOT);
    }
}
