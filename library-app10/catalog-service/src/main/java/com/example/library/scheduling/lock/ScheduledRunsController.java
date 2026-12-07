package com.example.library.scheduling.lock;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

/** ЛР10 — останні запуски запланованого завдання (лише ADMIN: /api/admin/**). Видно, який інстанс виконав кожен запуск. */
@RestController
@RequiredArgsConstructor
public class ScheduledRunsController {

    public record RunView(String job, String instance, Instant startedAt, int itemsProcessed) {
    }

    private final ScheduledJobRunRepository runs;

    @GetMapping("/api/admin/scheduled-runs")
    public List<RunView> runs() {
        return runs.findTop20ByOrderByIdDesc().stream()
                .map(r -> new RunView(r.getJobName(), r.getInstanceId(), r.getStartedAt(), r.getItemsProcessed()))
                .toList();
    }
}
