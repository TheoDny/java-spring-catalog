package com.catalog.account;

public final class AddressDto {

    private AddressDto() {
    }

    public record AddressRequest(
            String fullName,
            String line1,
            String line2,
            String city,
            String postalCode,
            String country,
            boolean defaultAddress) {
    }

    public record PatchAddressRequest(
            String fullName,
            String line1,
            String line2,
            String city,
            String postalCode,
            String country,
            int version) {
    }
}
