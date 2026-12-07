package com.example.library.audit;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * ЛР11 — хто зараз змінює дані. Джерело — SecurityContext:
 * <ul>
 *   <li>запит користувача (JWT / OIDC) -> його ім'я (preferred_username);</li>
 *   <li>імпорт CSV -> власний identity {@code system:csv-import} (ставить ImportIdentityListener у SecurityContext);</li>
 *   <li>користувача немає (Quartz, @Scheduled, старт застосунку, анонім) -> {@link #SYSTEM}.
 *       Свідоме рішення: поле «хто» ніколи не буває порожнім і видно, що зміну зробила система, а не людина.</li>
 * </ul>
 * Використовують і Spring Data auditing ({@link SecurityAuditorAware}), і ревізії Envers ({@link AuditRevisionListener}).
 */
public final class CurrentAuditor {

    public static final String SYSTEM = "system";

    private CurrentAuditor() {
    }

    public static String resolve() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken
                || auth.getName() == null || auth.getName().isBlank()) {
            return SYSTEM;
        }
        return auth.getName();
    }
}
