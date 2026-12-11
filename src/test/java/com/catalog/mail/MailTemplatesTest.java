package com.catalog.mail;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MailTemplatesTest {

    private MailTemplates templates;

    @BeforeEach
    void engine() {
        templates = new MailTemplates(new MailTemplateConfig().emailTemplateEngine());
    }

    @Test
    void wrapRendersSharedHtmlShellAroundPlainIntro() {
        RenderedMail mail = templates.wrap("Staff invitation", "Accept: https://shop.example/auth/invitation/tok");
        assertThat(mail.subject()).isEqualTo("Staff invitation");
        assertThat(mail.plainText()).isEqualTo("Accept: https://shop.example/auth/invitation/tok");
        assertThat(mail.html()).contains("MyCatalog");
        assertThat(mail.html()).contains("Staff invitation");
        assertThat(mail.html()).contains("Accept: https://shop.example/auth/invitation/tok");
        assertThat(mail.html()).contains("demo catalog");
        assertThat(mail.html()).doesNotContain("If the button does not work");
    }

    @Test
    void shellShowsCtaWhenUrlPresent() {
        RenderedMail mail = templates.renderShell(
                "Reset",
                "Reset your password",
                "Password reset",
                "Use the button to choose a new password.",
                "Reset password",
                "https://shop.example/auth/reset-password?token=abc",
                "plain");
        assertThat(mail.html()).contains("Reset password");
        assertThat(mail.html()).contains("https://shop.example/auth/reset-password?token=abc");
        assertThat(mail.html()).contains("If the button does not work");
    }

    @Test
    void invitationIncludesRoleAndAcceptUrl() {
        RenderedMail mail = templates.invitation("https://shop.example/auth/invitation/tok", "EMPLOYEE");
        assertThat(mail.subject()).isEqualTo("Staff invitation");
        assertThat(mail.plainText()).contains("EMPLOYEE");
        assertThat(mail.plainText()).contains("https://shop.example/auth/invitation/tok");
        assertThat(mail.plainText()).contains(MailTemplates.FOOTER);
        assertThat(mail.html()).contains("Accept invitation");
        assertThat(mail.html()).contains("EMPLOYEE");
    }

    @Test
    void passwordResetPutsTokenUrlOnItsOwnLine() {
        RenderedMail mail = templates.passwordReset("https://shop.example/auth/reset-password?token=abc");
        assertThat(mail.subject()).isEqualTo("Password reset");
        assertThat(mail.plainText()).contains("https://shop.example/auth/reset-password?token=abc");
        assertThat(mail.html()).contains("Reset password");
    }

    @Test
    void orderPreorderIncludesReferenceAndPayUrl() {
        RenderedMail mail = templates.orderPreorder("SO-1", "https://shop.example/preorders/tok");
        assertThat(mail.subject()).isEqualTo("Preorder SO-1");
        assertThat(mail.plainText()).contains("/preorders/tok");
        assertThat(mail.html()).contains("Pay or cancel");
    }

    @Test
    void orderPlacedUsesSpaTrackUrl() {
        RenderedMail mail = templates.orderPlaced("SO-2", "https://shop.example/orders/tok");
        assertThat(mail.subject()).isEqualTo("Order placed SO-2");
        assertThat(mail.plainText()).contains("/orders/tok");
        assertThat(mail.plainText()).doesNotContain("/orders/access/");
        assertThat(mail.html()).contains("Track order");
    }

    @Test
    void orderPreparingIncludesReference() {
        RenderedMail mail = templates.orderPreparing("SO-3", "https://shop.example");
        assertThat(mail.subject()).contains("SO-3");
        assertThat(mail.plainText()).contains("being prepared");
        assertThat(mail.html()).contains("Visit the store");
    }

    @Test
    void orderShippedIncludesReference() {
        RenderedMail mail = templates.orderShipped("SO-4", "https://shop.example");
        assertThat(mail.subject()).contains("on the way");
        assertThat(mail.plainText()).contains("SO-4");
        assertThat(mail.html()).contains("on the way");
    }

    @Test
    void orderDeliveredIncludesReference() {
        RenderedMail mail = templates.orderDelivered("SO-5", "https://shop.example");
        assertThat(mail.subject()).contains("delivered");
        assertThat(mail.plainText()).contains("SO-5");
        assertThat(mail.html()).contains("delivered");
    }

    @Test
    void orderCancelledIncludesMotive() {
        RenderedMail mail = templates.orderCancelled("SO-6", "Out of stock", "https://shop.example");
        assertThat(mail.subject()).isEqualTo("Order cancelled SO-6");
        assertThat(mail.plainText()).contains("Out of stock");
        assertThat(mail.html()).contains("Out of stock");
    }
}
