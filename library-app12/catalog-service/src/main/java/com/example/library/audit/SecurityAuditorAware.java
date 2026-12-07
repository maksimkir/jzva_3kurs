package com.example.library.audit;

import org.springframework.data.domain.AuditorAware;

import java.util.Optional;

/** ЛР11 — AuditorAware для Spring Data: заповнює @CreatedBy / @LastModifiedBy з SecurityContext. */
public class SecurityAuditorAware implements AuditorAware<String> {

    @Override
    public Optional<String> getCurrentAuditor() {
        return Optional.of(CurrentAuditor.resolve());
    }
}
