package com.catalog.mail;

/** HTML plus plaintext for one outbound message. */
public record RenderedMail(String subject, String plainText, String html) {
}
