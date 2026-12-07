package com.example.library.importing;

import com.example.library.entity.Book;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.Step;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.batch.core.launch.support.TaskExecutorJobLauncher;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.item.file.FlatFileItemReader;
import org.springframework.batch.item.file.FlatFileParseException;
import org.springframework.batch.item.file.LineMapper;
import org.springframework.batch.item.file.builder.FlatFileItemReaderBuilder;
import org.springframework.batch.item.file.mapping.BeanWrapperFieldSetMapper;
import org.springframework.batch.item.file.mapping.DefaultLineMapper;
import org.springframework.batch.item.file.transform.DelimitedLineTokenizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.transaction.PlatformTransactionManager;

import java.nio.charset.StandardCharsets;

/**
 * ЛР11 — chunk-oriented job імпорту книг з CSV:
 * reader (FlatFileItemReader) -> processor (BookImportProcessor) -> writer (BookImportWriter),
 * по {@code library.import.chunk-size} рядків в одній транзакції; некоректні рядки — skip з лімітом.
 */
@Configuration
public class BookImportJobConfig {

    public static final String JOB_NAME = "bookImportJob";
    public static final String STEP_NAME = "importBooks";

    @Bean
    Job bookImportJob(JobRepository jobRepository, Step importBooksStep) {
        return new JobBuilder(JOB_NAME, jobRepository).start(importBooksStep).build();
    }

    @Bean
    Step importBooksStep(JobRepository jobRepository, PlatformTransactionManager transactionManager,
                         FlatFileItemReader<BookCsvRow> bookCsvReader, BookImportProcessor processor,
                         BookImportWriter writer, BookImportSkipListener skipListener,
                         ImportIdentityListener identityListener, BookImportProperties properties) {
        return new StepBuilder(STEP_NAME, jobRepository)
                .<BookCsvRow, Book>chunk(properties.chunkSize(), transactionManager)  // chunk size — з конфігурації
                .reader(bookCsvReader)
                .processor(processor)
                .writer(writer)
                .faultTolerant()
                .skip(InvalidCsvRowException.class)      // правило порушено
                .skip(FlatFileParseException.class)      // рядок не розбирається (кількість колонок тощо)
                .skipLimit(properties.skipLimit())       // більше — job FAILED
                .listener(skipListener)
                .listener(identityListener)
                .build();
    }

    /** @StepScope — reader створюється для кожного запуску з ім'ям файлу з параметрів job-а. */
    @Bean
    @StepScope
    FlatFileItemReader<BookCsvRow> bookCsvReader(@Value("#{jobParameters['file']}") String fileName,
                                                 BookImportProperties properties) {
        return new FlatFileItemReaderBuilder<BookCsvRow>()
                .name("bookCsvReader")
                .resource(new FileSystemResource(ImportFiles.resolve(properties.directoryPath(), fileName)))
                .encoding(StandardCharsets.UTF_8.name())
                .linesToSkip(1)                          // заголовок
                .lineMapper(lineMapper())
                .build();
    }

    private static LineMapper<BookCsvRow> lineMapper() {
        DelimitedLineTokenizer tokenizer = new DelimitedLineTokenizer();
        tokenizer.setNames("title", "author", "isbn", "publishedYear", "description");
        tokenizer.setStrict(true);                       // інша кількість колонок -> FlatFileParseException -> skip
        BeanWrapperFieldSetMapper<BookCsvRow> fieldSetMapper = new BeanWrapperFieldSetMapper<>();
        fieldSetMapper.setTargetType(BookCsvRow.class);
        DefaultLineMapper<BookCsvRow> delegate = new DefaultLineMapper<>();
        delegate.setLineTokenizer(tokenizer);
        delegate.setFieldSetMapper(fieldSetMapper);
        return (line, lineNumber) -> {                   // номер рядка — щоб логувати skip
            BookCsvRow row = delegate.mapLine(line, lineNumber);
            row.setLineNumber(lineNumber);
            return row;
        };
    }

    /** Запуск у фоні: REST одразу відповідає 202, а job працює в окремому потоці. */
    @Bean
    JobLauncher asyncJobLauncher(JobRepository jobRepository) throws Exception {
        TaskExecutorJobLauncher launcher = new TaskExecutorJobLauncher();
        launcher.setJobRepository(jobRepository);
        launcher.setTaskExecutor(new SimpleAsyncTaskExecutor("book-import-"));
        launcher.afterPropertiesSet();
        return launcher;
    }
}
