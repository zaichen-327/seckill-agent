package com.question.seckillagent.domain.user;

public enum UserRole {
    USER,
    OPERATOR,
    ADMIN;

    public static UserRole parse(String value) {
        if (value == null) {
            return null;
        }
        try {
            return UserRole.valueOf(value);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public boolean canOperate() {
        return this == OPERATOR || this == ADMIN;
    }

    public boolean canAdmin() {
        return this == ADMIN;
    }
}
