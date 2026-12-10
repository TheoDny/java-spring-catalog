package com.catalog.storage;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;

import com.catalog.common.error.ApiException;
import com.catalog.config.AppProperties;

class ImageTypeRulesTest {

    @Test
    void rejectsNonImageContentType() {
        ImageStorageService service = new ImageStorageService(
                mock(software.amazon.awssdk.services.s3.S3Client.class),
                mock(software.amazon.awssdk.services.s3.presigner.S3Presigner.class),
                mock(MediaRepository.class),
                new AppProperties(
                        "http://localhost:5173",
                        new AppProperties.Cors("http://localhost:5173"),
                        new AppProperties.Session("catalog_session", false, "Lax"),
                        new AppProperties.Email(false, "noreply@localhost.com"),
                        new AppProperties.Admin("", ""),
                        new AppProperties.S3(
                                "http://localhost:3900", "garage", true, "k", "s",
                                "catalog-public", "catalog-private", "http://localhost:3902"),
                        new AppProperties.Seed(false, "DemoPassword1!"),
                        new AppProperties.Cron("")));
        MockMultipartFile file = new MockMultipartFile(
                "photo", "notes.txt", MediaType.TEXT_PLAIN_VALUE, "hello".getBytes());
        assertThatThrownBy(() -> service.uploadProfilePhoto(file)).isInstanceOf(ApiException.class);
    }
}
