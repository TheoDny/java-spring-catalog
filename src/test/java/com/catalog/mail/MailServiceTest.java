package com.catalog.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import com.catalog.config.AppProperties;

@ExtendWith(MockitoExtension.class)
class MailServiceTest {

    @Mock
    private OutboundEmailRepository emails;
    @Mock
    private JavaMailSender mailSender;

    private AppProperties disabled;
    private AppProperties enabled;

    @BeforeEach
    void props() {
        disabled = new AppProperties(
                "http://localhost:5173",
                new AppProperties.Cors("http://localhost:5173"),
                new AppProperties.Session("catalog_session", false),
                new AppProperties.Email(false, "noreply@localhost"),
                new AppProperties.Admin("admin@localhost", "secret"),
                new AppProperties.S3(
                        "http://localhost:3900", "garage", true, "k", "s",
                        "catalog-public", "catalog-private", "http://localhost:3902"),
                new AppProperties.Seed(false, "DemoPassword1!"));
        enabled = new AppProperties(
                disabled.publicBaseUrl(),
                disabled.cors(),
                disabled.session(),
                new AppProperties.Email(true, "noreply@localhost"),
                disabled.admin(),
                disabled.s3(),
                disabled.seed());
    }

    @Test
    void skippedWhenEmailDisabled() {
        MailService service = new MailService(emails, mailSender, disabled);
        service.send("ada@example.com", EmailKind.PASSWORD_RESET, "Reset", "body", null);
        verify(mailSender, never()).send(any(SimpleMailMessage.class));
        ArgumentCaptor<OutboundEmail> captor = ArgumentCaptor.forClass(OutboundEmail.class);
        verify(emails).save(captor.capture());
        assertThat(captor.getValue().getDeliveryStatus()).isEqualTo(DeliveryStatus.SKIPPED);
        assertThat(captor.getValue().getErrorDetail()).isNull();
    }

    @Test
    void sentWhenSmtpAccepts() {
        MailService service = new MailService(emails, mailSender, enabled);
        service.send("ada@example.com", EmailKind.INVITATION, "Invite", "body", null);
        verify(mailSender).send(any(SimpleMailMessage.class));
        ArgumentCaptor<OutboundEmail> captor = ArgumentCaptor.forClass(OutboundEmail.class);
        verify(emails).save(captor.capture());
        assertThat(captor.getValue().getDeliveryStatus()).isEqualTo(DeliveryStatus.SENT);
    }

    @Test
    void failedPersistsThenThrows() {
        doThrow(new MailSendException("down")).when(mailSender).send(any(SimpleMailMessage.class));
        MailService service = new MailService(emails, mailSender, enabled);
        assertThatThrownBy(() -> service.send("ada@example.com", EmailKind.ORDER_PLACED, "Placed", "body", "SO-1"))
                .isInstanceOf(com.catalog.mail.MailSendException.class);
        ArgumentCaptor<OutboundEmail> captor = ArgumentCaptor.forClass(OutboundEmail.class);
        verify(emails).save(captor.capture());
        assertThat(captor.getValue().getDeliveryStatus()).isEqualTo(DeliveryStatus.FAILED);
        assertThat(captor.getValue().getErrorDetail()).isEqualTo("down");
        assertThat(captor.getValue().getSaleOrderReference()).isEqualTo("SO-1");
    }
}
