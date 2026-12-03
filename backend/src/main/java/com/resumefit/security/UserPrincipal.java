package com.resumefit.security;

/** What the JWT filter puts in the SecurityContext. */
public record UserPrincipal(Long id, String email) {}
