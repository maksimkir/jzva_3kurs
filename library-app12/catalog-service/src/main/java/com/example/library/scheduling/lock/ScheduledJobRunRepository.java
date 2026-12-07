package com.example.library.scheduling.lock;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ScheduledJobRunRepository extends JpaRepository<ScheduledJobRun, Long> {

    List<ScheduledJobRun> findTop20ByOrderByIdDesc();

    long countByJobName(String jobName);
}
