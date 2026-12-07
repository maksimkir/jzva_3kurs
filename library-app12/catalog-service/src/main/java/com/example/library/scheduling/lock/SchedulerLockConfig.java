package com.example.library.scheduling.lock;

import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;

import javax.sql.DataSource;

/**
 * ЛР10 — @Scheduled + ShedLock. Блокування зберігається в БД (таблиця {@code shedlock}, changeset 007):
 * коли запущено кілька інстансів, метод з @SchedulerLock в один момент виконує лише той, хто перший
 * записав блокування; інші пропускають цей запуск.
 * {@code usingDbTime()} — час береться з БД, а не з годинників інстансів (вони можуть розходитись).
 */
@Configuration
@EnableScheduling
@EnableSchedulerLock(defaultLockAtMostFor = "PT10M")
@ConditionalOnProperty(prefix = "library.scheduler-lock", name = "enabled", havingValue = "true", matchIfMissing = true)
public class SchedulerLockConfig {

    @Bean
    LockProvider lockProvider(DataSource dataSource) {
        return new JdbcTemplateLockProvider(JdbcTemplateLockProvider.Configuration.builder()
                .withJdbcTemplate(new JdbcTemplate(dataSource))
                .usingDbTime()
                .build());
    }
}
