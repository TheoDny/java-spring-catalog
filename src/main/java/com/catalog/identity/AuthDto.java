package com.catalog.identity;

import java.util.List;
import java.util.UUID;

import com.catalog.cart.CartDto;

public final class AuthDto {

    private AuthDto() {
    }

    public record RegisterRequest(
            String email,
            String password,
            String passwordConfirmation,
            String firstName,
            String lastName,
            List<CartDto.GuestLineInput> guestCart) {
    }

    public record LoginRequest(String email, String password, List<CartDto.GuestLineInput> guestCart) {
    }

    public record RegisterResponse(
            MeDto.MeResponse me,
            CartDto.CartResponse cart,
            List<CartDto.CartAdjustment> adjustments,
            UUID transferredPreorderId) {
    }

    public record LoginResponse(MeDto.MeResponse me, CartDto.CartResponse cart, List<CartDto.CartAdjustment> adjustments) {
    }

    public record PasswordResetRequest(String email) {
    }

    public record PasswordResetConfirmRequest(String token, String password, String passwordConfirmation) {
    }

    public record InvitationView(String email, AccountRole role) {
    }

    public record AcceptInvitationRequest(
            String password,
            String passwordConfirmation,
            String firstName,
            String lastName) {
    }

    public record AcceptInvitationResponse(MeDto.MeResponse me) {
    }
}
