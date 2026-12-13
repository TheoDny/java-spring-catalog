package com.catalog.common;

import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;

/** Guest checkout and similar checks that cannot rely on a form schema. */
public final class Emails {

    private Emails() {
    }

    /** True when `email` is a single RFC-like address (Jakarta Mail strict parse). */
    public static boolean isValid(String email) {
        if (email == null) {
            return false;
        }
        String value = email.trim();
        if (value.isEmpty() || value.indexOf('@') < 1 || value.endsWith("@") || value.indexOf('@') != value.lastIndexOf('@')) {
            return false;
        }
        try {
            InternetAddress address = new InternetAddress(value, true);
            address.validate();
            return value.equals(address.getAddress());
        } catch (AddressException ex) {
            return false;
        }
    }
}
