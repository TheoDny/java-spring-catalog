package com.catalog.mail;

import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.catalog.config.AppProperties;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;

@Service
public class MailService {

    private final OutboundEmailRepository emails;
    private final JavaMailSender mailSender;
    private final AppProperties properties;
    private final MailTemplates templates;

    public MailService(
            OutboundEmailRepository emails,
            JavaMailSender mailSender,
            AppProperties properties,
            MailTemplates templates) {
        this.emails = emails;
        this.mailSender = mailSender;
        this.properties = properties;
        this.templates = templates;
    }

    /**
     * Wraps a plaintext body in the shared HTML shell. The stored row keeps
     * {@code body} unchanged.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void send(String to, EmailKind kind, String subject, String body, String saleOrderReference) {
        RenderedMail rendered = templates.wrap(subject, body);
        deliver(to, kind, subject, body, rendered.html(), saleOrderReference);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void send(String to, EmailKind kind, RenderedMail content, String saleOrderReference) {
        deliver(to, kind, content.subject(), content.plainText(), content.html(), saleOrderReference);
    }

    /**
     * Persists successful and skipped attempts. A delivery failure leaves no
     * outbound-email row and is propagated to the caller.
     */
    private void deliver(
            String to,
            EmailKind kind,
            String subject,
            String body,
            String html,
            String saleOrderReference) {
        boolean enabled = properties.email().enabled();
        DeliveryStatus status = DeliveryStatus.SKIPPED;
        if (enabled) {
            try {
                MimeMessage mime = mailSender.createMimeMessage();
                MimeMessageHelper helper = new MimeMessageHelper(mime, true, MailTemplateConfig.ENCODING);
                helper.setFrom(properties.email().from());
                helper.setTo(to);
                helper.setSubject(subject);
                helper.setText(body, html);
                mailSender.send(mime);
                status = DeliveryStatus.SENT;
            } catch (MailException | MessagingException ex) {
                throw new MailSendException(ex);
            }
        }
        OutboundEmail row = new OutboundEmail();
        row.setToEmail(to);
        row.setKind(kind);
        row.setSubject(subject);
        row.setBody(body);
        row.setSaleOrderReference(saleOrderReference);
        row.setDeliveryStatus(status);
        emails.save(row);
    }

    public void sendQuietly(String to, EmailKind kind, String subject, String body, String saleOrderReference) {
        try {
            send(to, kind, subject, body, saleOrderReference);
        } catch (MailSendException ignored) {
            // Some events keep their business result when notification fails.
        }
    }

    public void sendQuietly(String to, EmailKind kind, RenderedMail content, String saleOrderReference) {
        try {
            send(to, kind, content, saleOrderReference);
        } catch (MailSendException ignored) {
            // Some events keep their business result when notification fails.
        }
    }
}
