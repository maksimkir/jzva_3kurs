package com.example.library.scheduling.lock;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** ЛР10 — журнал запусків запланованого завдання: який інстанс і коли його виконав. */
@Entity
@Table(name = "scheduled_job_runs")
@Getter
@NoArgsConstructor
public class ScheduledJobRun {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "job_name", nullable = false, length = 64)
    private String jobName;

    @Column(name = "instance_id", nullable = false)
    private String instanceId;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "items_processed", nullable = false)
    private int itemsProcessed;

    public ScheduledJobRun(String jobName, String instanceId, Instant startedAt, int itemsProcessed) {
        this.jobName = jobName;
        this.instanceId = instanceId;
        this.startedAt = startedAt;
        this.itemsProcessed = itemsProcessed;
    }
}
