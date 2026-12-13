package com.catalog.mail;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Writes mail HTML to {@code build/mail-preview} without SMTP.
 * Run {@code ./gradlew previewMail}, then open {@code build/mail-preview/index.html}.
 */
public final class MailPreview {

    private MailPreview() {
    }

    public static void main(String[] args) throws IOException {
        Path dir = args.length > 0 ? Path.of(args[0]) : Path.of("build", "mail-preview");
        Files.createDirectories(dir);
        MailTemplates templates = new MailTemplates(new MailTemplateConfig().emailTemplateEngine());
        Map<String, RenderedMail> mails = new LinkedHashMap<>();
        addSamples(templates, mails);

        StringBuilder index = new StringBuilder();
        index.append("<!DOCTYPE html><html lang=\"en\"><head><meta charset=\"UTF-8\">");
        index.append("<title>MyCatalog mail preview</title>");
        index.append("<style>body{font-family:Inter,Arial,sans-serif;margin:24px;background:#f7faf8;color:#18332d}");
        index.append("nav a{margin-right:12px;color:#0b6b4f} iframe{width:100%;max-width:640px;height:720px;border:1px solid #dfe8e4;");
        index.append("background:#fff} section{margin:32px 0} pre{white-space:pre-wrap;background:#fff;padding:12px;");
        index.append("border:1px solid #dfe8e4;max-width:640px}</style></head><body>");
        index.append("<h1>MyCatalog mail preview</h1><p>Sample data only. No SMTP.</p><nav>");
        for (String name : mails.keySet()) {
            index.append("<a href=\"#").append(name).append("\">").append(name).append("</a>");
        }
        index.append("</nav>");
        for (Map.Entry<String, RenderedMail> entry : mails.entrySet()) {
            String name = entry.getKey();
            RenderedMail mail = entry.getValue();
            Files.writeString(dir.resolve(name + ".html"), mail.html(), StandardCharsets.UTF_8);
            Files.writeString(dir.resolve(name + ".txt"), mail.plainText(), StandardCharsets.UTF_8);
            index.append("<section id=\"").append(name).append("\">");
            index.append("<h2>").append(escape(mail.subject())).append("</h2>");
            index.append("<iframe src=\"").append(name).append(".html\" title=\"").append(escape(mail.subject()));
            index.append("\"></iframe>");
            index.append("<h3>Plaintext</h3><pre>").append(escape(mail.plainText())).append("</pre></section>");
        }
        index.append("</body></html>");
        Path indexFile = dir.resolve("index.html");
        Files.writeString(indexFile, index.toString(), StandardCharsets.UTF_8);
        System.out.println("Wrote " + indexFile.toAbsolutePath());
    }

    static void addSamples(MailTemplates templates, Map<String, RenderedMail> mails) {
        String shop = "http://localhost:5173";
        mails.put("invitation", templates.invitation(shop + "/auth/invitation/sample-token", "EMPLOYEE"));
        mails.put("password-reset", templates.passwordReset(shop + "/auth/reset-password?token=sample-token"));
        mails.put("order-preorder", templates.orderPreorder("SO-1001", shop + "/preorders/sample-token"));
        mails.put("order-placed", templates.orderPlaced("SO-1001", shop + "/orders/sample-token"));
        mails.put("order-preparing", templates.orderPreparing("SO-1001", shop));
        mails.put("order-shipped", templates.orderShipped("SO-1001", shop));
        mails.put("order-delivered", templates.orderDelivered("SO-1001", shop));
        mails.put("order-cancelled", templates.orderCancelled("SO-1001", "Customer changed their mind.", shop));
    }

    private static String escape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
