package ru.insurance.model;

public record SessionTokens(String sessionToken, String csrfToken, long maxAgeSeconds) {}
