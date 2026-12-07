package com.example.library.importing;

import com.example.library.exception.ResourceNotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.StepExecution;
import org.springframework.batch.core.explore.JobExplorer;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.batch.core.repository.JobExecutionAlreadyRunningException;
import org.springframework.batch.core.repository.JobInstanceAlreadyCompleteException;
import org.springframework.batch.core.repository.JobRestartException;
import org.springframework.batch.core.JobParametersInvalidException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.nio.file.Path;
import java.time.LocalDateTime;

/**
 * ЛР11 — запуск і стан імпорту.
 * <p>
 * Параметри job-а: {@code file} і {@code checksum} — ІДЕНТИФІКУЮЧІ (разом визначають «той самий файл»),
 * {@code launchedBy} — ні. Spring Batch не запустить вдруге вже завершений JobInstance з тими самими
 * ідентифікуючими параметрами -> {@link ImportAlreadyDoneException} (409).
 * {@code force=true} додає ідентифікуючий параметр {@code rerunAt} — це новий JobInstance, свідомий повторний запуск.
 */
@Slf4j
@Service
public class BookImportService {

    /** Стан запуску з лічильниками кроку. */
    public record ImportStatus(Long executionId, String status, String exitStatus, String file, String launchedBy,
                               LocalDateTime startTime, LocalDateTime endTime,
                               long readCount, long writeCount, long filterCount, long skipCount,
                               long readSkipCount, long processSkipCount, long writeSkipCount) {
    }

    private final JobLauncher launcher;
    private final Job job;
    private final JobExplorer explorer;
    private final BookImportProperties properties;

    public BookImportService(@Qualifier("asyncJobLauncher") JobLauncher launcher,
                             @Qualifier(BookImportJobConfig.JOB_NAME) Job job,
                             JobExplorer explorer, BookImportProperties properties) {
        this.launcher = launcher;
        this.job = job;
        this.explorer = explorer;
        this.properties = properties;
    }

    public ImportStatus start(String fileName, boolean force, String launchedBy) {
        Path file = ImportFiles.resolve(properties.directoryPath(), fileName);     // path traversal -> 400, немає -> 404
        JobParametersBuilder params = new JobParametersBuilder()
                .addString("file", fileName, true)
                .addString("checksum", ImportFiles.sha256(file), true)
                .addString("launchedBy", launchedBy, false);
        if (force) {
            params.addLong("rerunAt", System.currentTimeMillis(), true);
        }
        JobParameters jobParameters = params.toJobParameters();
        try {
            JobExecution execution = launcher.run(job, jobParameters);
            log.info("[import] {} started import of {} (execution {}, force={})", launchedBy, fileName, execution.getId(), force);
            return toStatus(execution);
        } catch (JobInstanceAlreadyCompleteException e) {
            throw new ImportAlreadyDoneException("Файл " + fileName + " з таким самим вмістом уже імпортовано. "
                    + "Для свідомого повторного запуску передайте force=true");
        } catch (JobExecutionAlreadyRunningException e) {
            throw new ImportAlreadyDoneException("Імпорт файлу " + fileName + " уже виконується");
        } catch (JobRestartException | JobParametersInvalidException e) {
            throw new ImportAlreadyDoneException("Імпорт файлу " + fileName + " не можна запустити: " + e.getMessage());
        }
    }

    public ImportStatus status(Long executionId) {
        JobExecution execution = explorer.getJobExecution(executionId);
        if (execution == null || !BookImportJobConfig.JOB_NAME.equals(execution.getJobInstance().getJobName())) {
            throw new ResourceNotFoundException("Import execution " + executionId + " not found");
        }
        return toStatus(execution);
    }

    private static ImportStatus toStatus(JobExecution execution) {
        long read = 0, write = 0, filter = 0, skip = 0, readSkip = 0, processSkip = 0, writeSkip = 0;
        for (StepExecution step : execution.getStepExecutions()) {
            read += step.getReadCount();
            write += step.getWriteCount();
            filter += step.getFilterCount();
            skip += step.getSkipCount();
            readSkip += step.getReadSkipCount();
            processSkip += step.getProcessSkipCount();
            writeSkip += step.getWriteSkipCount();
        }
        JobParameters p = execution.getJobParameters();
        return new ImportStatus(execution.getId(), execution.getStatus().name(), execution.getExitStatus().getExitCode(),
                p.getString("file"), p.getString("launchedBy"), execution.getStartTime(), execution.getEndTime(),
                read, write, filter, skip, readSkip, processSkip, writeSkip);
    }
}
