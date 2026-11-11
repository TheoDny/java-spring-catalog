package com.catalog.seed;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

import javax.imageio.ImageIO;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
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

    private final S3Client s3Client;
    private final MediaRepository media;
    private final AppProperties properties;

    DemoMediaFactory(S3Client s3Client, MediaRepository media, AppProperties properties) {
        this.s3Client = s3Client;
        this.media = media;
        this.properties = properties;
    }

    /**
     * Uploads a labeled PNG to the public bucket and persists the media row.
     */
    Media publicPng(int width, int height, Color fill, String label) {
        byte[] bytes = png(width, height, fill, label);
        String key = Ids.v7() + ".png";
        String bucket = properties.s3().bucketPublic();
        s3Client.putObject(
                PutObjectRequest.builder()
                        .bucket(bucket)
                        .key(key)
                        .contentType("image/png")
                        .build(),
                RequestBody.fromBytes(bytes));
        Media row = new Media();
        row.setBucket(bucket);
        row.setObjectKey(key);
        row.setVisibility(MediaVisibility.PUBLIC);
        row.setContentType("image/png");
        row.setByteSize(bytes.length);
        row.setWidth(width);
        row.setHeight(height);
        return media.save(row);
    }

    private static byte[] png(int width, int height, Color fill, String label) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setColor(fill);
            graphics.fillRect(0, 0, width, height);
            graphics.setColor(Color.WHITE);
            graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, Math.max(28, width / 18)));
            graphics.drawString(label, 40, height / 2);
        } finally {
            graphics.dispose();
        }
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
