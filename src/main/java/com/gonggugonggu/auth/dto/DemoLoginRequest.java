package com.gonggugonggu.auth.dto;

import jakarta.validation.constraints.NotNull;

public record DemoLoginRequest(@NotNull Account account) {
    public enum Account {
        OPERATOR,
        MEMBER
    }
}
