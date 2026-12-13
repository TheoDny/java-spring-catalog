package com.catalog.identity;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.catalog.audit.ApplicationLogAction;
import com.catalog.audit.ApplicationLogResources;
import com.catalog.audit.ApplicationLogService;
import com.catalog.common.SecurityHelper;
import com.catalog.common.error.ErrorCode;
import com.catalog.common.error.Errors;
import com.catalog.order.SaleOrderRepository;
import com.catalog.storage.ImageStorageService;

@Service
public class MeService {

    private final AccountRepository accounts;
    private final SessionRepository sessions;
    private final SessionService sessionService;
    private final AccountViewService accountViewService;
    private final PasswordEncoder passwordEncoder;
    private final SaleOrderRepository orders;
    private final ImageStorageService images;
    private final ApplicationLogService applicationLogs;

    public MeService(
            AccountRepository accounts,
            SessionRepository sessions,
            SessionService sessionService,
            AccountViewService accountViewService,
            PasswordEncoder passwordEncoder,
            SaleOrderRepository orders,
            ImageStorageService images,
            ApplicationLogService applicationLogs) {
        this.accounts = accounts;
        this.sessions = sessions;
        this.sessionService = sessionService;
        this.accountViewService = accountViewService;
        this.passwordEncoder = passwordEncoder;
        this.orders = orders;
        this.images = images;
        this.applicationLogs = applicationLogs;
    }

    @Transactional(readOnly = true)
    public MeDto.MeResponse me() {
        return accountViewService.toMe(loadAccount());
    }

    @Transactional
    public MeDto.MeResponse patch(MeDto.PatchMeRequest request) {
        Account account = loadAccount();
        if (request.version() != account.getVersion()) {
            throw Errors.conflict(ErrorCode.VERSION_CONFLICT, "Stale version.");
        }
        account.setFirstName(request.firstName().trim());
        account.setLastName(request.lastName().trim());
        applicationLogs.recordCurrentActorAudit(
                ApplicationLogAction.PROFILE_UPDATED,
                ApplicationLogResources.ACCOUNT,
                account.getId(),
                "Updated profile name.");
        return accountViewService.toMe(account);
    }

    @Transactional
    public MeDto.MeResponse patchEmail(MeDto.PatchEmailRequest request) {
        SecurityHelper.requireCustomer();
        Account account = loadAccount();
        if (request.version() != account.getVersion()) {
            throw Errors.conflict(ErrorCode.VERSION_CONFLICT, "Stale version.");
        }
        if (!passwordEncoder.matches(request.currentPassword(), account.getPasswordHash())) {
            throw Errors.of(HttpStatus.UNAUTHORIZED, ErrorCode.INVALID_CREDENTIALS, "Invalid password.");
        }
        String email = request.email().trim();
        if (accounts.existsByEmailIgnoreCase(email) && !email.equalsIgnoreCase(account.getEmail())) {
            throw Errors.conflict(ErrorCode.EMAIL_TAKEN, "Email is already in use.");
        }
        if (orders.findGuestPreorderByEmail(email).isPresent()) {
            throw Errors.conflict(ErrorCode.GUEST_PREORDER_EMAIL, "Guest preorder uses this email.");
        }
        account.setEmail(email);
        applicationLogs.recordCurrentActorAudit(
                ApplicationLogAction.EMAIL_CHANGED,
                ApplicationLogResources.ACCOUNT,
                account.getId(),
                "Changed account email.");
        return accountViewService.toMe(account);
    }

    @Transactional
    public void patchPassword(MeDto.PatchPasswordRequest request) {
        if (request.password() == null || !request.password().equals(request.passwordConfirmation())) {
            throw Errors.validation("Passwords do not match.");
        }
        Account account = loadAccount();
        if (!passwordEncoder.matches(request.currentPassword(), account.getPasswordHash())) {
            throw Errors.of(HttpStatus.UNAUTHORIZED, ErrorCode.INVALID_CREDENTIALS, "Invalid password.");
        }
        account.setPasswordHash(passwordEncoder.encode(request.password()));
        sessionService.revokeAllExcept(account.getId(), SecurityHelper.requirePrincipal().sessionId());
        applicationLogs.recordCurrentActorAudit(
                ApplicationLogAction.PASSWORD_CHANGED,
                ApplicationLogResources.ACCOUNT,
                account.getId(),
                "Changed password.");
    }

    @Transactional
    public MeDto.PhotoResponse putPhoto(MultipartFile file) {
        if (!SecurityHelper.requirePrincipal().isEmployeePlus()) {
            throw Errors.forbidden();
        }
        Account account = loadAccount();
        account.setPhoto(images.uploadProfilePhoto(file));
        applicationLogs.recordCurrentActorAudit(
                ApplicationLogAction.PHOTO_UPDATED,
                ApplicationLogResources.ACCOUNT,
                account.getId(),
                "Updated profile photo.");
        return new MeDto.PhotoResponse(images.publicUrl(account.getPhoto()));
    }

    @Transactional
    public void deletePhoto() {
        if (!SecurityHelper.requirePrincipal().isEmployeePlus()) {
            throw Errors.forbidden();
        }
        Account account = loadAccount();
        account.setPhoto(null);
        applicationLogs.recordCurrentActorAudit(
                ApplicationLogAction.PHOTO_DELETED,
                ApplicationLogResources.ACCOUNT,
                account.getId(),
                "Deleted profile photo.");
    }

    @Transactional(readOnly = true)
    public MeDto.SessionsResponse sessions() {
        CatalogPrincipal principal = SecurityHelper.requirePrincipal();
        List<MeDto.SessionItem> items = sessions.findByAccountIdAndRevokedAtIsNullOrderByStartedAtDesc(principal.accountId())
                .stream()
                .map(s -> new MeDto.SessionItem(
                        s.getId(),
                        s.getDeviceType(),
                        s.getBrowserName(),
                        s.getBrowserVersion(),
                        s.getOperatingSystem(),
                        s.getUserAgentLabel(),
                        s.getIpAddress(),
                        s.getStartedAt(),
                        s.getLastSeenAt(),
                        s.getId().equals(principal.sessionId()),
                        s.getAcceptLanguage(),
                        s.getTimeZone()))
                .toList();
        return new MeDto.SessionsResponse(items);
    }

    @Transactional
    public void revokeSession(UUID sessionId) {
        CatalogPrincipal principal = SecurityHelper.requirePrincipal();
        if (sessionId.equals(principal.sessionId())) {
            throw Errors.conflict(ErrorCode.CURRENT_SESSION, "Cannot revoke current session.");
        }
        Session session = sessions.findById(sessionId)
                .filter(s -> s.getAccount().getId().equals(principal.accountId()))
                .filter(s -> s.getRevokedAt() == null)
                .orElseThrow(Errors::notFound);
        session.setRevokedAt(java.time.Instant.now());
        applicationLogs.recordCurrentActorAudit(
                ApplicationLogAction.SESSION_REVOKED,
                ApplicationLogResources.SESSION,
                session.getId(),
                "Revoked a session.");
    }

    private Account loadAccount() {
        UUID id = SecurityHelper.requirePrincipal().accountId();
        return accounts.findById(id).orElseThrow(Errors::notFound);
    }
}
