package com.catalog.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Properties;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.javamail.JavaMailSender;

import com.catalog.config.AppProperties;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;

@ExtendWith(MockitoExtension.class)
class MailServiceTest {

    @Mock
    private OutboundEmailRepository emails;
    @Mock
    private JavaMailSender mailSender;
    @Mock
    private MailTemplates templates;

    private AppProperties disabled;
    private AppProperties enabled;

    @BeforeEach
    void props() {
        disabled = new AppProperties(
                "http://localhost:5173",
                new AppProperties.Cors("http://localhost:5173"),
                new AppProperties.Session("catalog_session", false, "Lax"),
                new AppProperties.Email(false, "noreply@localhost.com"),
                new AppProperties.Admin("admin@localhost.com", "secret"),
                new AppProperties.S3(
                        "http://localhost:3900", "garage", true, "k", "s",
                        "catalog-public", "catalog-private", "http://localhost:3902"),
                new AppProperties.Seed(false, "DemoPassword1!"),
                new AppProperties.Cron(""));
        enabled = new AppProperties(
                disabled.publicBaseUrl(),
                disabled.cors(),
                disabled.session(),
                new AppProperties.Email(true, "noreply@localhost.com"),
                disabled.admin(),
                disabled.s3(),
                disabled.seed(),
                disabled.cron());
        when(templates.wrap(anyString(), anyString()))
                .thenAnswer(invocation -> new RenderedMail(
                        invocation.getArgument(0),
                        invocation.getArgument(1),
                        "<html>styled</html>"));
    }

    @Test
    void skippedWhenEmailDisabled() {
        MailService service = new MailService(emails, mailSender, disabled, templates);
        service.send("ada@example.com", EmailKind.PASSWORD_RESET, "Reset", "body", null);
        verify(mailSender, never()).send(any(MimeMessage.class));
        ArgumentCaptor<OutboundEmail> captor = ArgumentCaptor.forClass(OutboundEmail.class);
        verify(emails).save(captor.capture());
        assertThat(captor.getValue().getDeliveryStatus()).isEqualTo(DeliveryStatus.SKIPPED);
        assertThat(captor.getValue().getBody()).isEqualTo("body");
        assertThat(captor.getValue().getErrorDetail()).isNull();
    }

    @Test
    void sentWhenSmtpAccepts() throws Exception {
        MimeMessage mime = new MimeMessage(Session.getInstance(new Properties()));
        when(mailSender.createMimeMessage()).thenReturn(mime);
        MailService service = new MailService(emails, mailSender, enabled, templates);
        service.send("ada@example.com", EmailKind.INVITATION, "Invite", "body", null);
        verify(mailSender).send(mime);
        mime.saveChanges();
        assertThat(mime.getContentType()).contains("multipart");
        ArgumentCaptor<OutboundEmail> captor = ArgumentCaptor.forClass(OutboundEmail.class);
        verify(emails).save(captor.capture());
        assertThat(captor.getValue().getDeliveryStatus()).isEqualTo(DeliveryStatus.SENT);
    }

    @Test
    void failedDoesNotPersistAndThrowsApiError() {
        MimeMessage mime = new MimeMessage(Session.getInstance(new Properties()));
        when(mailSender.createMimeMessage()).thenReturn(mime);
        doThrow(new org.springframework.mail.MailSendException("down")).when(mailSender).send(any(MimeMessage.class));
        MailService service = new MailService(emails, mailSender, enabled, templates);
        assertThatThrownBy(() -> service.send("ada@example.com", EmailKind.ORDER_PLACED, "Placed", "body", "SO-1"))
                .isInstanceOf(com.catalog.mail.MailSendException.class)
                .hasMessage("Email delivery failed.");
        verify(emails, never()).save(any(OutboundEmail.class));
    }
}
