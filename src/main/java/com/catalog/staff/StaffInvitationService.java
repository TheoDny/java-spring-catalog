package com.catalog.staff;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.catalog.audit.ApplicationLogAction;
import com.catalog.audit.ApplicationLogResources;
import com.catalog.audit.ApplicationLogService;
import com.catalog.common.SecurityHelper;
import com.catalog.common.error.ErrorCode;
import com.catalog.common.error.Errors;
import com.catalog.config.AppProperties;
import com.catalog.identity.Account;
import com.catalog.identity.AccountRepository;
import com.catalog.identity.AccountRole;
import com.catalog.identity.Invitation;
import com.catalog.identity.InvitationRepository;
import com.catalog.identity.InvitationStatus;
import com.catalog.identity.TokenHasher;
import com.catalog.mail.EmailKind;
import com.catalog.mail.MailService;
import com.catalog.mail.MailTemplates;

@Service
public class StaffInvitationService {

    private static final Duration INVITE_TTL = Duration.ofDays(7);

    private final InvitationRepository invitations;
    private final AccountRepository accounts;
    private final TokenHasher tokenHasher;
    private final MailService mail;
    private final MailTemplates mailTemplates;
    private final AppProperties properties;
    private final ApplicationLogService applicationLogs;

    public StaffInvitationService(
            InvitationRepository invitations,
            AccountRepository accounts,
            TokenHasher tokenHasher,
            MailService mail,
            MailTemplates mailTemplates,
            AppProperties properties,
            ApplicationLogService applicationLogs) {
        this.invitations = invitations;
        this.accounts = accounts;
        this.tokenHasher = tokenHasher;
        this.mail = mail;
        this.mailTemplates = mailTemplates;
        this.properties = properties;
        this.applicationLogs = applicationLogs;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> list() {
        SecurityHelper.requireManagerPlus();
        List<Map<String, Object>> items = invitations.findAllByOrderByCreatedAtDesc().stream().map(this::item).toList();
        return Map.of("items", items);
    }

    @Transactional
    public Map<String, Object> create(StaffInvitationDto.CreateRequest request) {
        SecurityHelper.requireManagerPlus();
        Account inviter = accounts.findById(SecurityHelper.requirePrincipal().accountId()).orElseThrow(Errors::notFound);
        if (request.role() == null
                || request.role() == AccountRole.ADMIN
                || request.role() == AccountRole.CUSTOMER) {
            throw Errors.forbidden();
        }
        if (request.role() == AccountRole.MANAGER && inviter.getRole() != AccountRole.ADMIN) {
            throw Errors.forbidden();
        }
        if (accounts.existsByEmailIgnoreCase(request.email())) {
            throw Errors.conflict(ErrorCode.EMAIL_TAKEN, "Email in use.");
        }
        if (invitations.findPendingByEmail(request.email()).isPresent()) {
            throw Errors.conflict(ErrorCode.PENDING_INVITATION, "Pending invitation exists.");
        }
        String secret = tokenHasher.newSecret();
        Invitation invitation = new Invitation();
        invitation.setEmail(request.email().trim());
        invitation.setRole(request.role());
        invitation.setTokenHash(tokenHasher.hash(secret));
        invitation.setExpiresAt(Instant.now().plus(INVITE_TTL));
        invitation.setStatus(InvitationStatus.PENDING);
        invitation.setInvitedBy(inviter);
        invitations.save(invitation);
        String link = properties.publicBaseUrl() + "/auth/invitation/" + secret;
        mail.send(
                invitation.getEmail(),
                EmailKind.INVITATION,
                mailTemplates.invitation(link, invitation.getRole().name()),
                null);
        applicationLogs.recordCurrentActorAudit(
                ApplicationLogAction.INVITATION_CREATED,
                ApplicationLogResources.INVITATION,
                invitation.getId(),
                "Created staff invitation.");
        return item(invitation);
    }

    @Transactional
    public Map<String, Object> resend(UUID invitationId) {
        SecurityHelper.requireManagerPlus();
        Invitation invitation = invitations.findById(invitationId).orElseThrow(Errors::notFound);
        if (invitation.getStatus() != InvitationStatus.PENDING) {
            throw Errors.conflict(ErrorCode.CANCEL_NOT_ALLOWED, "Not pending.");
        }
        invitation.setStatus(InvitationStatus.SUPERSEDED);
        String secret = tokenHasher.newSecret();
        Invitation next = new Invitation();
        next.setEmail(invitation.getEmail());
        next.setRole(invitation.getRole());
        next.setTokenHash(tokenHasher.hash(secret));
        next.setExpiresAt(Instant.now().plus(INVITE_TTL));
        next.setStatus(InvitationStatus.PENDING);
        next.setInvitedBy(invitation.getInvitedBy());
        invitations.save(next);
        String link = properties.publicBaseUrl() + "/auth/invitation/" + secret;
        mail.send(next.getEmail(), EmailKind.INVITATION, mailTemplates.invitation(link, next.getRole().name()), null);
        applicationLogs.recordCurrentActorAudit(
                ApplicationLogAction.INVITATION_RESENT,
                ApplicationLogResources.INVITATION,
                next.getId(),
                "Resent staff invitation.");
        return item(next);
    }

    private Map<String, Object> item(Invitation invitation) {
        return Map.of(
                "id", invitation.getId(),
                "email", invitation.getEmail(),
                "role", invitation.getRole().name(),
                "status", invitation.getStatus().name(),
                "expiresAt", invitation.getExpiresAt(),
                "invitedBy", invitation.getInvitedBy().getId());
    }
}
