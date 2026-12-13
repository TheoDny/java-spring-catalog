package com.catalog.storage;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.util.Iterator;
import java.util.Locale;
import java.util.Set;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.catalog.common.Ids;
import com.catalog.common.error.ApiException;
import com.catalog.common.error.ErrorCode;
import com.catalog.config.AppProperties;

import net.coobird.thumbnailator.Thumbnails;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

@Service
public class ImageStorageService {

    private static final Set<String> ALLOWED = Set.of("image/jpeg", "image/png", "image/webp");

    private final S3Client s3Client;
    private final S3Presigner presigner;
    private final MediaRepository mediaRepository;
    private final AppProperties properties;

    public ImageStorageService(
            S3Client s3Client,
            S3Presigner presigner,
            MediaRepository mediaRepository,
            AppProperties properties) {
        this.s3Client = s3Client;
        this.presigner = presigner;
        this.mediaRepository = mediaRepository;
        this.properties = properties;
    }

    public Media uploadProfilePhoto(MultipartFile file) {
        return upload(file, MediaVisibility.PRIVATE, 256, 256, true);
    }

    public Media uploadProductOrCarousel(MultipartFile file) {
        return upload(file, MediaVisibility.PUBLIC, 1080, 1080, false);
    }

    public String publicUrl(Media media) {
        if (media == null) {
            return null;
        }
        if (media.getVisibility() == MediaVisibility.PUBLIC) {
            String base = properties.s3().publicBaseUrl();
            if (base.endsWith("/")) {
                base = base.substring(0, base.length() - 1);
            }
            return base + "/" + media.getObjectKey();
        }
        GetObjectRequest get = GetObjectRequest.builder()
                .bucket(media.getBucket())
                .key(media.getObjectKey())
                .build();
        return presigner.presignGetObject(GetObjectPresignRequest.builder()
                .signatureDuration(Duration.ofMinutes(15))
                .getObjectRequest(get)
                .build()).url().toString();
    }

    private Media upload(MultipartFile file, MediaVisibility visibility, int maxW, int maxH, boolean square) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION, "Image file is required.");
        }
        String contentType = normalizeType(file.getContentType());
        if (!ALLOWED.contains(contentType)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION, "Only JPEG, PNG, or WebP images are allowed.");
        }
        try {
            byte[] original = file.getBytes();
            DecodedImage decoded = decode(original);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            var spec = Thumbnails.of(decoded.image());
            if (square) {
                spec.forceSize(maxW, maxH);
            } else {
                spec.size(maxW, maxH).keepAspectRatio(true);
            }
            spec.outputFormat(formatName(contentType)).toOutputStream(out);
            byte[] bytes = out.toByteArray();
            BufferedImage written = ImageIO.read(new ByteArrayInputStream(bytes));
            String key = Ids.v7() + extension(contentType);
            String bucket = visibility == MediaVisibility.PUBLIC
                    ? properties.s3().bucketPublic()
                    : properties.s3().bucketPrivate();
            s3Client.putObject(
                    PutObjectRequest.builder()
                            .bucket(bucket)
                            .key(key)
                            .contentType(contentType)
                            .build(),
                    RequestBody.fromBytes(bytes));
            Media media = new Media();
            media.setBucket(bucket);
            media.setObjectKey(key);
            media.setVisibility(visibility);
            media.setContentType(contentType);
            media.setByteSize(bytes.length);
            media.setWidth(written.getWidth());
            media.setHeight(written.getHeight());
            return mediaRepository.save(media);
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION, "Could not read image bytes.");
        }
    }

    private static String normalizeType(String contentType) {
        if (contentType == null) {
            return "";
        }
        String lower = contentType.toLowerCase(Locale.ROOT);
        if (lower.contains("jpeg") || lower.contains("jpg")) {
            return "image/jpeg";
        }
        if (lower.contains("png")) {
            return "image/png";
        }
        if (lower.contains("webp")) {
            return "image/webp";
        }
        return lower;
    }

    private static String formatName(String contentType) {
        return switch (contentType) {
            case "image/png" -> "png";
            case "image/webp" -> "webp";
            default -> "jpg";
        };
    }

    private static String extension(String contentType) {
        return switch (contentType) {
            case "image/png" -> ".png";
            case "image/webp" -> ".webp";
            default -> ".jpg";
        };
    }

    private static DecodedImage decode(byte[] bytes) throws IOException {
        try (InputStream in = new ByteArrayInputStream(bytes);
                ImageInputStream iis = ImageIO.createImageInputStream(in)) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(iis);
            if (!readers.hasNext()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION, "Unrecognized image format.");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(iis, true, true);
                BufferedImage image = reader.read(0);
                return new DecodedImage(image);
            } finally {
                reader.dispose();
            }
        }
    }

    private record DecodedImage(BufferedImage image) {
    }
}
