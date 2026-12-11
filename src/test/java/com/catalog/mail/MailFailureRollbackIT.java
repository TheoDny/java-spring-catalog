package com.catalog.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.doThrow;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.catalog.identity.AccountRepository;
import com.catalog.identity.InvitationRepository;
import com.catalog.identity.InvitationStatus;
import com.catalog.identity.PasswordResetTokenRepository;
import com.catalog.order.SaleOrderRepository;
import com.catalog.support.AbstractPostgresIT;
import com.catalog.support.CatalogFixtures;
import com.catalog.support.CatalogFixtures.SellableProduct;
import com.catalog.support.ItClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.http.Cookie;

class MailFailureRollbackIT extends AbstractPostgresIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper mapper;

    @Autowired
    private SaleOrderRepository orders;

    @Autowired
    private InvitationRepository invitations;

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private PasswordResetTokenRepository resetTokens;

    @MockitoBean
    private MailService mail;

    private ItClient http;
    private CatalogFixtures fixtures;

    @BeforeEach
    void client() {
        http = new ItClient(mockMvc, mapper);
        fixtures = new CatalogFixtures(http);
    }

    @Test
    void preorderFailureRollsBackOrderAndStockReservation() throws Exception {
        Cookie admin = http.loginAdmin();
        SellableProduct product = fixtures.publishedProduct(admin, 2);
        String email = ItClient.uniqueEmail("preorder-mail-failure");
        failMailFor(email, EmailKind.ORDER_PREORDER);

        JsonNode error = http.postJson(
                "/api/v1/checkout/preorders",
                null,
                CatalogFixtures.guestAddressJson(email, product.id(), 1),
                503);

        assertThat(error.path("error").path("code").asText()).isEqualTo("EMAIL_DELIVERY_FAILED");
        assertThat(orders.findGuestPreorderByEmail(email)).isEmpty();
        JsonNode productAfter = http.getJson("/api/v1/staff/products/" + product.id(), admin, 200);
        assertThat(productAfter.path("stockQuantity").asInt()).isEqualTo(2);
    }

    @Test
    void invitationCreateAndResendFailuresKeepPriorState() throws Exception {
        Cookie admin = http.loginAdmin();
        String failedCreateEmail = ItClient.uniqueEmail("invite-create-mail-failure");
        failMailFor(failedCreateEmail, EmailKind.INVITATION);

        JsonNode createError = http.postJson(
                "/api/v1/staff/invitations",
                admin,
                """
                        {"email":"%s","role":"EMPLOYEE"}
                        """.formatted(failedCreateEmail),
                503);

        assertThat(createError.path("error").path("code").asText()).isEqualTo("EMAIL_DELIVERY_FAILED");
        assertThat(invitations.findPendingByEmail(failedCreateEmail)).isEmpty();

        String resendEmail = ItClient.uniqueEmail("invite-resend-mail-failure");
        JsonNode original = http.postJson(
                "/api/v1/staff/invitations",
                admin,
                """
                        {"email":"%s","role":"EMPLOYEE"}
                        """.formatted(resendEmail),
                201);
        failMailFor(resendEmail, EmailKind.INVITATION);

        JsonNode resendError = http.postEmpty(
                "/api/v1/staff/invitations/" + original.path("id").asText() + "/resend",
                admin,
                503);

        assertThat(resendError.path("error").path("code").asText()).isEqualTo("EMAIL_DELIVERY_FAILED");
        assertThat(invitations.findAllByOrderByCreatedAtDesc())
                .filteredOn(invitation -> invitation.getEmail().equals(resendEmail))
                .singleElement()
                .satisfies(invitation -> {
                    assertThat(invitation.getId().toString()).isEqualTo(original.path("id").asText());
                    assertThat(invitation.getStatus()).isEqualTo(InvitationStatus.PENDING);
                });
    }

    @Test
    void passwordResetFailureKeepsThePreviousActiveToken() throws Exception {
        String email = ItClient.uniqueEmail("reset-mail-failure");
        http.register(email, "Password1!");
        http.postJson("/api/v1/auth/password-resets", null, "{\"email\":\"%s\"}".formatted(email), 204);
        var account = accounts.findByEmailIgnoreCase(email).orElseThrow();
        var previousToken = resetTokens.findByAccountIdAndUsedAtIsNull(account.getId()).getFirst();
        failMailFor(email, EmailKind.PASSWORD_RESET);

        JsonNode error = http.postJson(
                "/api/v1/auth/password-resets",
                null,
                "{\"email\":\"%s\"}".formatted(email),
                503);

        assertThat(error.path("error").path("code").asText()).isEqualTo("EMAIL_DELIVERY_FAILED");
        assertThat(resetTokens.findByAccountIdAndUsedAtIsNull(account.getId()))
                .singleElement()
                .satisfies(token -> assertThat(token.getId()).isEqualTo(previousToken.getId()));
    }

    private void failMailFor(String email, EmailKind kind) {
        MailSendException failure = new MailSendException(new IllegalStateException("SMTP unavailable"));
        doThrow(failure)
                .when(mail)
                .send(eq(email), eq(kind), anyString(), anyString(), nullable(String.class));
        doThrow(failure)
                .when(mail)
                .send(eq(email), eq(kind), org.mockito.ArgumentMatchers.any(RenderedMail.class), nullable(String.class));
    }
}
