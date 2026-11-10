package com.catalog.identity;

public enum AccountRole {
    CUSTOMER,
    EMPLOYEE,
    MANAGER,
    ADMIN;

    public boolean isStaff() {
        return this != CUSTOMER;
    }

    public boolean isEmployeePlus() {
        return this == EMPLOYEE || this == MANAGER || this == ADMIN;
    }

    public boolean isManagerPlus() {
        return this == MANAGER || this == ADMIN;
    }
}
