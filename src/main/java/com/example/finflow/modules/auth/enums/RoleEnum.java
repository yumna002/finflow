package com.example.finflow.modules.auth.enums;

public enum RoleEnum {
    USER("user"),
    ADMIN("admin");

    private final String authority;

    RoleEnum(String authority) {
        this.authority = authority;
    }

    public String authority() {
        return authority;
    }
}
