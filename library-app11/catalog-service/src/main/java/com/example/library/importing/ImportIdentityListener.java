package com.example.library.importing;

import org.springframework.batch.core.ExitStatus;
import org.springframework.batch.core.StepExecution;
import org.springframework.batch.core.StepExecutionListener;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * ЛР11 — імпорт виконується з ВЛАСНИМ identity: на час кроку в SecurityContext потоку імпорту стоїть
 * {@value #IMPORT_IDENTITY}. Тому AuditorAware і ревізії Envers записують саме його — в audit видно,
 * що зміну зробив імпорт, а не людина (хто запустив імпорт — у параметрі job-а launchedBy).
 */
@Component
public class ImportIdentityListener implements StepExecutionListener {

    public static final String IMPORT_IDENTITY = "system:csv-import";

    @Override
    public void beforeStep(StepExecution stepExecution) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                IMPORT_IDENTITY, null, List.of(new SimpleGrantedAuthority("ROLE_IMPORT"))));
    }

    @Override
    public ExitStatus afterStep(StepExecution stepExecution) {
        SecurityContextHolder.clearContext();
        return stepExecution.getExitStatus();
    }
}
