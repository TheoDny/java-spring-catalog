package com.catalog.mail;

import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.catalog.config.AppProperties;

@Service
public class MailService {

    private final OutboundEmailRepository emails;
    private final JavaMailSender mailSender;
    private final AppProperties properties;

    public MailService(OutboundEmailRepository emails, JavaMailSender mailSender, AppProperties properties) {
        this.emails = emails;
        this.mailSender = mailSender;
        this.properties = properties;
    }

    /**
     * Persists {@code outbound_emails} after the send attempt. Callers should catch
     * {@link MailSendException} so the business action still commits.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void send(String to, EmailKind kind, String subject, String body, String saleOrderReference) {
        boolean enabled = properties.email().enabled();
        DeliveryStatus status = DeliveryStatus.SKIPPED;
        String error = null;
        MailException sendFailure = null;
        if (enabled) {
            try {
                SimpleMailMessage message = new SimpleMailMessage();
                message.setFrom(properties.email().from());
                message.setTo(to);
                message.setSubject(subject);
                message.setText(body);
                mailSender.send(message);
                status = DeliveryStatus.SENT;
            } catch (MailException ex) {
                status = DeliveryStatus.FAILED;
                error = trimError(ex.getMessage());
                sendFailure = ex;
            }
        }
        OutboundEmail row = new OutboundEmail();
        row.setToEmail(to);
        row.setKind(kind);
        row.setSubject(subject);
        row.setBody(body);
        row.setSaleOrderReference(saleOrderReference);
        row.setDeliveryStatus(status);
        row.setErrorDetail(error);
        emails.save(row);
        if (sendFailure != null) {
            throw new MailSendException("SMTP delivery failed.", sendFailure);
        }
    }

    public void sendQuietly(String to, EmailKind kind, String subject, String body, String saleOrderReference) {
        try {
            send(to, kind, subject, body, saleOrderReference);
        } catch (MailSendException ignored) {
            // Spec §22.19: mail failure does not undo the business action.
        }
    }

    private static String trimError(String message) {
        if (message == null || message.isBlank()) {
            return "SMTP send failed.";
        }
        return message.length() > 2000 ? message.substring(0, 2000) : message;
    }
}
