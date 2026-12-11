package com.catalog.mail;

import java.util.Locale;
import java.util.Map;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

@Component
public class MailTemplates {

    static final String SHOP_NAME = "MyCatalog";
    static final String FOOTER = "This is a demo catalog. Payments and delivery are simulated.";

    private final TemplateEngine templates;

    public MailTemplates(@Qualifier("emailTemplateEngine") TemplateEngine templates) {
        this.templates = templates;
    }

    /**
     * Shared HTML shell around a plain intro. Used until a kind has its own
     * copy templates. Persisted plaintext stays {@code intro} so existing
     * callers and tests keep working.
     */
    public RenderedMail wrap(String subject, String intro) {
        return renderShell(subject, subject, subject, intro, null, null, intro);
    }

    public RenderedMail invitation(String acceptUrl, String role) {
        String heading = "You are invited to the staff workspace";
        String intro = "Join as " + role + ". This invitation expires in 7 days.";
        return compose(
                "invitation",
                "Staff invitation",
                "Accept your invitation to the Catalog staff workspace.",
                heading,
                intro,
                "Accept invitation",
                acceptUrl,
                Map.of("role", role));
    }

    public RenderedMail passwordReset(String resetUrl) {
        return compose(
                "password-reset",
                "Password reset",
                "Reset your Catalog password.",
                "Reset your password",
                "This link expires in 5 minutes. If you did not request it, you can ignore this message.",
                "Reset password",
                resetUrl,
                Map.of());
    }

    public RenderedMail orderPreorder(String reference, String payUrl) {
        return compose(
                "order-preorder",
                "Preorder " + reference,
                "Your preorder " + reference + " is reserved.",
                "Your preorder is reserved",
                "Order " + reference + " is held for 24 hours. Pay or cancel from the link below.",
                "Pay or cancel",
                payUrl,
                Map.of("reference", reference));
    }

    public RenderedMail orderPlaced(String reference, String trackUrl) {
        return compose(
                "order-placed",
                "Order placed " + reference,
                "Your order " + reference + " was placed.",
                "Your order was placed",
                "Order " + reference + " is confirmed. Track it from the link below.",
                "Track order",
                trackUrl,
                Map.of("reference", reference));
    }

    public RenderedMail orderPreparing(String reference, String shopUrl) {
        return compose(
                "order-preparing",
                "Order " + reference + " is being prepared",
                "Your order " + reference + " is being prepared.",
                "We are preparing your order",
                "Order " + reference + " is now being prepared.",
                "Visit the store",
                shopUrl,
                Map.of("reference", reference));
    }

    public RenderedMail orderShipped(String reference, String shopUrl) {
        return compose(
                "order-shipped",
                "Order " + reference + " is on the way",
                "Your order " + reference + " has been dispatched.",
                "Your order is on the way",
                "Order " + reference + " has been handed to the carrier (simulated).",
                "Visit the store",
                shopUrl,
                Map.of("reference", reference));
    }

    public RenderedMail orderDelivered(String reference, String shopUrl) {
        return compose(
                "order-delivered",
                "Order " + reference + " was delivered",
                "Your order " + reference + " was delivered.",
                "Your order was delivered",
                "Order " + reference + " is marked as delivered (simulated).",
                "Visit the store",
                shopUrl,
                Map.of("reference", reference));
    }

    public RenderedMail orderCancelled(String reference, String motive, String shopUrl) {
        String reason = motive == null || motive.isBlank() ? "No motive was given." : motive.trim();
        return compose(
                "order-cancelled",
                "Order cancelled " + reference,
                "Your order " + reference + " was cancelled.",
                "Your order was cancelled",
                "Order " + reference + " was cancelled. " + reason,
                "Visit the store",
                shopUrl,
                Map.of("reference", reference, "motive", reason));
    }

    RenderedMail compose(
            String textName,
            String subject,
            String preheader,
            String heading,
            String intro,
            String ctaLabel,
            String ctaUrl,
            Map<String, Object> extras) {
        Context ctx = shellContext(preheader, heading, intro, ctaLabel, ctaUrl);
        extras.forEach(ctx::setVariable);
        String html = templates.process("html/layout", ctx);
        String text = templates.process("text/" + textName, ctx);
        return new RenderedMail(subject, text.replace("\r\n", "\n").trim(), html);
    }

    RenderedMail renderShell(
            String subject,
            String preheader,
            String heading,
            String intro,
            String ctaLabel,
            String ctaUrl,
            String plainText) {
        Context ctx = shellContext(preheader, heading, intro, ctaLabel, ctaUrl);
        String html = templates.process("html/layout", ctx);
        return new RenderedMail(subject, plainText, html);
    }

    private static Context shellContext(
            String preheader,
            String heading,
            String intro,
            String ctaLabel,
            String ctaUrl) {
        Context ctx = new Context(Locale.ENGLISH);
        ctx.setVariable("shopName", SHOP_NAME);
        ctx.setVariable("preheader", preheader);
        ctx.setVariable("heading", heading);
        ctx.setVariable("intro", intro);
        ctx.setVariable("ctaLabel", ctaLabel);
        ctx.setVariable("ctaUrl", ctaUrl);
        ctx.setVariable("hasCta", ctaUrl != null && !ctaUrl.isBlank());
        ctx.setVariable("footer", FOOTER);
        return ctx;
    }
}
