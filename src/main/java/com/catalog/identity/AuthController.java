package com.catalog.identity;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthDto.RegisterResponse register(
            @RequestBody AuthDto.RegisterRequest request,
            HttpServletRequest http,
            HttpServletResponse response) {
        return authService.register(request, http, response);
    }

    @PostMapping("/login")
    public AuthDto.LoginResponse login(
            @RequestBody AuthDto.LoginRequest request,
            HttpServletRequest http,
            HttpServletResponse response) {
        return authService.login(request, http, response);
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpServletRequest http, HttpServletResponse response) {
        authService.logout(http, response);
    }

    @PostMapping("/password-resets")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void passwordReset(@RequestBody AuthDto.PasswordResetRequest request, HttpServletRequest http) {
        authService.requestPasswordReset(request, http);
    }

    @PostMapping("/password-resets/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void passwordResetConfirm(@RequestBody AuthDto.PasswordResetConfirmRequest request) {
        authService.confirmPasswordReset(request);
    }

    @GetMapping("/invitations/{token}")
    public AuthDto.InvitationView invitation(@PathVariable String token) {
        return authService.invitation(token);
    }

    @PostMapping(value = "/invitations/{token}/accept", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public AuthDto.AcceptInvitationResponse acceptJson(
            @PathVariable String token,
            @RequestBody AuthDto.AcceptInvitationRequest body,
            HttpServletRequest http,
            HttpServletResponse response) {
        return authService.acceptInvitation(token, body, null, http, response);
    }

    @PostMapping(value = "/invitations/{token}/accept", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public AuthDto.AcceptInvitationResponse acceptMultipart(
            @PathVariable String token,
            @RequestPart("password") String password,
            @RequestPart("passwordConfirmation") String passwordConfirmation,
            @RequestPart("firstName") String firstName,
            @RequestPart("lastName") String lastName,
            @RequestPart(value = "photo", required = false) MultipartFile photo,
            HttpServletRequest http,
            HttpServletResponse response) {
        AuthDto.AcceptInvitationRequest body =
                new AuthDto.AcceptInvitationRequest(password, passwordConfirmation, firstName, lastName);
        return authService.acceptInvitation(token, body, photo, http, response);
    }
}
