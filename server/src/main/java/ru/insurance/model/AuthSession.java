package ru.insurance.model;

public record AuthSession(AuthUser user, SessionTokens tokens) {}
