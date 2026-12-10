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
     * Persists successful and skipped attempts. A delivery failure leaves no
     * outbound-email row and is propagated to the caller.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void send(String to, EmailKind kind, String subject, String body, String saleOrderReference) {
        boolean enabled = properties.email().enabled();
        DeliveryStatus status = DeliveryStatus.SKIPPED;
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
}
