package com.catalog.staff;

public final class StaffOrderDto {

    private StaffOrderDto() {
    }

    public record CancelRequest(String motive) {
    }
}
