package com.catalog.identity;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.catalog.audit.ApplicationLogAction;
import com.catalog.audit.ApplicationLogActorKind;
import com.catalog.audit.ApplicationLogResources;
import com.catalog.audit.ApplicationLogService;
import com.catalog.cart.CartDto;
import com.catalog.cart.CartService;
import com.catalog.common.SlidingWindowRateLimiter;
import com.catalog.common.error.ErrorCode;
import com.catalog.common.error.Errors;
import com.catalog.config.AppProperties;
import com.catalog.mail.EmailKind;
import com.catalog.mail.MailService;
import com.catalog.mail.MailTemplates;
import com.catalog.order.SaleOrder;
import com.catalog.order.SaleOrderRepository;
import com.catalog.order.ShopperType;
import com.catalog.storage.ImageStorageService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Service
public class AuthService {

    private static final Duration RESET_TTL = Duration.ofMinutes(5);
    private static final Duration INVITE_TTL = Duration.ofDays(7);

    private final AccountRepository accounts;
    private final PasswordEncoder passwordEncoder;
    private final SessionService sessionService;
    private final TokenHasher tokenHasher;
    private final CartService cartService;
    private final AccountViewService accountViewService;
    private final SaleOrderRepository orders;
    private final PasswordResetTokenRepository resetTokens;
    private final InvitationRepository invitations;
    private final MailService mailService;
    private final MailTemplates mailTemplates;
    private final AppProperties properties;
    private final ImageStorageService images;
    private final SlidingWindowRateLimiter rateLimiter;
    private final ApplicationLogService applicationLogs;

    public AuthService(
            AccountRepository accounts,
            PasswordEncoder passwordEncoder,
            SessionService sessionService,
            TokenHasher tokenHasher,
            CartService cartService,
            AccountViewService accountViewService,
            SaleOrderRepository orders,
            PasswordResetTokenRepository resetTokens,
            InvitationRepository invitations,
            MailService mailService,
            MailTemplates mailTemplates,
            AppProperties properties,
            ImageStorageService images,
            SlidingWindowRateLimiter rateLimiter,
            ApplicationLogService applicationLogs) {
        this.accounts = accounts;
        this.passwordEncoder = passwordEncoder;
        this.sessionService = sessionService;
        this.tokenHasher = tokenHasher;
        this.cartService = cartService;
        this.accountViewService = accountViewService;
        this.orders = orders;
        this.resetTokens = resetTokens;
        this.invitations = invitations;
        this.mailService = mailService;
        this.mailTemplates = mailTemplates;
        this.properties = properties;
        this.images = images;
        this.rateLimiter = rateLimiter;
        this.applicationLogs = applicationLogs;
    }

    @Transactional
    public AuthDto.RegisterResponse register(AuthDto.RegisterRequest request, HttpServletRequest http, HttpServletResponse response) {
        validatePasswords(request.password(), request.passwordConfirmation());
        validateName(request.firstName(), request.lastName());
        String email = normalizeEmail(request.email());
        if (accounts.existsByEmailIgnoreCase(email)) {
            throw Errors.conflict(ErrorCode.EMAIL_TAKEN, "Email is already in use.");
        }
        Account account = new Account();
        account.setEmail(email);
        account.setPasswordHash(passwordEncoder.encode(request.password()));
        account.setFirstName(request.firstName().trim());
        account.setLastName(request.lastName().trim());
        account.setRole(AccountRole.CUSTOMER);
        accounts.save(account);
        applicationLogs.recordAudit(
                ApplicationLogActorKind.ACCOUNT,
                account.getId(),
                ApplicationLogAction.REGISTER,
                ApplicationLogResources.ACCOUNT,
                account.getId(),
                "Registered customer account.");

        UUID transferred = orders.findGuestPreorderByEmail(email).map(preorder -> {
            preorder.setCustomer(account);
            preorder.setShopperType(ShopperType.CUSTOMER);
            return preorder.getId();
        }).orElse(null);

        sessionService.create(account, http, response);
        List<CartDto.CartAdjustment> adjustments = new ArrayList<>();
        CartDto.CartResponse cart = cartService.getOrCreate(account.getId());
        if (request.guestCart() != null && !request.guestCart().isEmpty()) {
            cart = cartService.merge(account.getId(), request.guestCart());
            adjustments = cart.adjustments();
        }
        return new AuthDto.RegisterResponse(accountViewService.toMe(account), cart, adjustments, transferred);
    }

    @Transactional
    public AuthDto.LoginResponse login(AuthDto.LoginRequest request, HttpServletRequest http, HttpServletResponse response) {
        String email = normalizeEmail(request.email());
        Account account = accounts.findByEmailIgnoreCase(email).orElse(null);
        if (account == null || !passwordEncoder.matches(request.password(), account.getPasswordHash())) {
            if (account != null) {
                applicationLogs.recordAuditIsolated(
                        ApplicationLogActorKind.ACCOUNT,
                        account.getId(),
                        ApplicationLogAction.LOGIN_FAILED,
                        ApplicationLogResources.ACCOUNT,
                        account.getId(),
                        "Login failed.");
            } else {
                applicationLogs.recordAuditIsolated(
                        ApplicationLogActorKind.GUEST,
                        null,
                        ApplicationLogAction.LOGIN_FAILED,
                        ApplicationLogResources.ACCOUNT,
                        null,
                        "Login failed.");
            }
            throw Errors.of(HttpStatus.UNAUTHORIZED, ErrorCode.INVALID_CREDENTIALS, "Invalid credentials.");
        }
        sessionService.create(account, http, response);
        applicationLogs.recordAudit(
                ApplicationLogActorKind.ACCOUNT,
                account.getId(),
                ApplicationLogAction.LOGIN,
                ApplicationLogResources.ACCOUNT,
                account.getId(),
                "Logged in.");
        List<CartDto.CartAdjustment> adjustments = new ArrayList<>();
        CartDto.CartResponse cart = cartService.getOrCreate(account.getId());
        if (request.guestCart() != null && !request.guestCart().isEmpty()) {
            cart = cartService.merge(account.getId(), request.guestCart());
            adjustments = cart.adjustments();
        }
        return new AuthDto.LoginResponse(accountViewService.toMe(account), cart, adjustments);
    }

    @Transactional
    public void logout(HttpServletRequest request, HttpServletResponse response) {
        String secret = readCookie(request);
        Session session = secret == null ? null : sessionService.loadValid(secret);
        if (session != null) {
            sessionService.revoke(session);
            applicationLogs.recordAudit(
                    ApplicationLogActorKind.ACCOUNT,
                    session.getAccount().getId(),
                    ApplicationLogAction.LOGOUT,
                    ApplicationLogResources.SESSION,
                    session.getId(),
                    "Logged out.");
        }
        sessionService.clearCookie(response);
    }

    @Transactional
    public void requestPasswordReset(AuthDto.PasswordResetRequest request, HttpServletRequest http) {
        String ip = http.getRemoteAddr() == null ? "unknown" : http.getRemoteAddr();
        rateLimiter.check("password-reset:" + ip, 5, Duration.ofMinutes(15));
        String email = normalizeEmail(request.email());
        accounts.findByEmailIgnoreCase(email).ifPresent(account -> {
            resetTokens.findByAccountIdAndUsedAtIsNull(account.getId()).forEach(t -> t.setUsedAt(Instant.now()));
            String token = tokenHasher.newSecret();
            PasswordResetToken row = new PasswordResetToken();
            row.setAccount(account);
            row.setTokenHash(tokenHasher.hash(token));
            row.setExpiresAt(Instant.now().plus(RESET_TTL));
            resetTokens.save(row);
            String link = properties.publicBaseUrl() + "/auth/reset-password?token=" + token;
            mailService.send(
                    account.getEmail(),
                    EmailKind.PASSWORD_RESET,
                    mailTemplates.passwordReset(link),
                    null);
        });
    }

    @Transactional
    public void confirmPasswordReset(AuthDto.PasswordResetConfirmRequest request) {
        validatePasswords(request.password(), request.passwordConfirmation());
        PasswordResetToken token = resetTokens.findByTokenHash(tokenHasher.hash(request.token()))
                .filter(t -> t.getUsedAt() == null)
                .filter(t -> t.getExpiresAt().isAfter(Instant.now()))
                .orElseThrow(Errors::notFound);
        Account account = token.getAccount();
        account.setPasswordHash(passwordEncoder.encode(request.password()));
        token.setUsedAt(Instant.now());
        sessionService.revokeAll(account.getId());
        applicationLogs.recordAudit(
                ApplicationLogActorKind.ACCOUNT,
                account.getId(),
                ApplicationLogAction.PASSWORD_RESET_CONFIRMED,
                ApplicationLogResources.ACCOUNT,
                account.getId(),
                "Password reset confirmed.");
    }

    @Transactional(readOnly = true)
    public AuthDto.InvitationView invitation(String rawToken) {
        Invitation invitation = invitations.findByTokenHash(tokenHasher.hash(rawToken))
                .filter(i -> i.getStatus() == InvitationStatus.PENDING)
                .filter(i -> i.getExpiresAt().isAfter(Instant.now()))
                .orElseThrow(Errors::notFound);
        return new AuthDto.InvitationView(invitation.getEmail(), invitation.getRole());
    }

    @Transactional
    public AuthDto.AcceptInvitationResponse acceptInvitation(
            String rawToken, AuthDto.AcceptInvitationRequest body, MultipartFile photo,
            HttpServletRequest http, HttpServletResponse response) {
        validatePasswords(body.password(), body.passwordConfirmation());
        validateName(body.firstName(), body.lastName());
        Invitation invitation = invitations.findByTokenHash(tokenHasher.hash(rawToken))
                .filter(i -> i.getStatus() == InvitationStatus.PENDING)
                .filter(i -> i.getExpiresAt().isAfter(Instant.now()))
                .orElseThrow(Errors::notFound);
        if (accounts.existsByEmailIgnoreCase(invitation.getEmail())) {
            throw Errors.conflict(ErrorCode.EMAIL_TAKEN, "Email is already in use.");
        }
        Account account = new Account();
        account.setEmail(invitation.getEmail());
        account.setPasswordHash(passwordEncoder.encode(body.password()));
        account.setFirstName(body.firstName().trim());
        account.setLastName(body.lastName().trim());
        account.setRole(invitation.getRole());
        if (photo != null && !photo.isEmpty()) {
            account.setPhoto(images.uploadProfilePhoto(photo));
        }
        accounts.save(account);
        invitation.setStatus(InvitationStatus.ACCEPTED);
        invitation.setAcceptedAt(Instant.now());
        applicationLogs.recordAudit(
                ApplicationLogActorKind.ACCOUNT,
                account.getId(),
                ApplicationLogAction.INVITATION_ACCEPTED,
                ApplicationLogResources.INVITATION,
                invitation.getId(),
                "Accepted staff invitation.");
        sessionService.create(account, http, response);
        return new AuthDto.AcceptInvitationResponse(accountViewService.toMe(account));
    }

    private static void validatePasswords(String password, String confirmation) {
        if (password == null || confirmation == null || !password.equals(confirmation)) {
            throw Errors.validation("Passwords do not match.");
        }
        if (password.length() < 8 || password.length() > 128) {
            throw Errors.validation("Invalid password length.");
        }
    }

    private static void validateName(String first, String last) {
        if (first == null || first.isBlank() || first.length() > 80 || last == null || last.isBlank() || last.length() > 80) {
            throw Errors.validation("Invalid name.");
        }
    }

    private static String normalizeEmail(String email) {
        if (email == null || email.isBlank() || email.length() > 254) {
            throw Errors.validation("Invalid email.");
        }
        return email.trim();
    }

    private String readCookie(HttpServletRequest request) {
        if (request.getCookies() == null) {
            return null;
        }
        String name = properties.session().cookieName();
        for (var cookie : request.getCookies()) {
            if (name.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }
}
