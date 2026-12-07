package com.example.library.exception;

import com.example.library.order.OrderValidationException;
import com.example.library.reporting.ReportRenderingException;
import com.example.library.reporting.ReportTooLargeException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import com.example.library.importing.ImportAlreadyDoneException;
import com.example.library.importing.ImportFileNotFoundException;
import com.example.library.importing.InvalidImportFileException;
import com.example.library.bookinfo.BookInfoCircuitOpenException;
import com.example.library.bookinfo.BookInfoNotFoundException;
import com.example.library.bookinfo.BookInfoUnavailableException;
import com.example.library.aop.RateLimitExceededException;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.LinkedHashMap;
import java.util.Map;

// Діє лише на REST-контролери. AccessDeniedException свідомо НЕ перехоплюється —
// його обробляє Spring Security (ExceptionTranslationFilter) і повертає 403.
@Slf4j
@RestControllerAdvice(annotations = RestController.class)
public class GlobalExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail handleNotFound(ResourceNotFoundException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(e -> errors.put(e.getField(), e.getDefaultMessage()));
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Validation failed");
        pd.setProperty("errors", errors);
        return pd;
    }

    /** ЛР4: RateLimitedAspect -> 429 Too Many Requests + Retry-After. */
    @ExceptionHandler(RateLimitExceededException.class)
    public ResponseEntity<ProblemDetail> handleRateLimit(RateLimitExceededException ex) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, ex.getMessage());
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.getRetryAfterSeconds()))
                .body(pd);
    }

    /**
     * ЛР5: пул фонових завдань переповнений. Це очікувана ситуація перевантаження, а не баг,
     * тому — 503 Service Unavailable з чітким «спробуйте пізніше» і Retry-After, а не випадкова 500.
     */
    @ExceptionHandler(TaskRejectedException.class)
    public ResponseEntity<ProblemDetail> handleTaskRejected(TaskRejectedException ex) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                "Сервер зараз перевантажений фоновими завданнями. Спробуйте, будь ласка, пізніше.");
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .header(HttpHeaders.RETRY_AFTER, "5")
                .body(pd);
    }

    /** ЛР9: book-info-service не має даних про книгу (HTTP 404 або gRPC NOT_FOUND — однаково). */
    @ExceptionHandler(BookInfoNotFoundException.class)
    public ProblemDetail handleBookInfoNotFound(BookInfoNotFoundException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    /** ЛР9: book-info-service недоступний (з'єднання, тайм-аут, deadline, 5xx...) — 503, а не 500 і не зависання. */
    @ExceptionHandler(BookInfoUnavailableException.class)
    public ResponseEntity<ProblemDetail> handleBookInfoUnavailable(BookInfoUnavailableException ex) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                "Сервіс даних про книги зараз недоступний. Спробуйте, будь ласка, пізніше.");
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .header(HttpHeaders.RETRY_AFTER, "5")
                .body(pd);
    }

    /**
     * ЛР10: автоматичний вимикач розімкнений — запит до book-info-service навіть не надсилався.
     * Окремо від BookInfoUnavailableException: інше пояснення і Retry-After = час розімкнення з конфігурації.
     */
    @ExceptionHandler(BookInfoCircuitOpenException.class)
    public ResponseEntity<ProblemDetail> handleCircuitOpen(BookInfoCircuitOpenException ex) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage());
        pd.setTitle("Circuit breaker open");
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.getRetryAfterSeconds()))
                .body(pd);
    }

    // ---------- ЛР11: імпорт CSV ----------

    /** Недопустиме ім'я файлу (path traversal: "../", "/etc/...", не .csv). */
    @ExceptionHandler(InvalidImportFileException.class)
    public ProblemDetail handleInvalidImportFile(InvalidImportFileException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(ImportFileNotFoundException.class)
    public ProblemDetail handleImportFileNotFound(ImportFileNotFoundException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    /** Той самий файл уже імпортовано (або імпортується) — повтор лише з force=true. */
    @ExceptionHandler(ImportAlreadyDoneException.class)
    public ProblemDetail handleImportAlreadyDone(ImportAlreadyDoneException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
    }

    // ---------- ЛР12: замовлення і звіти ----------

    @ExceptionHandler(OrderValidationException.class)
    public ProblemDetail handleOrderValidation(OrderValidationException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage());
    }

    /** Записів більше за ліміт PDF-звіту — зрозуміла помилка замість гігантського файлу. */
    @ExceptionHandler(ReportTooLargeException.class)
    public ProblemDetail handleReportTooLarge(ReportTooLargeException ex) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage());
        pd.setTitle("Report too large");
        return pd;
    }

    /** Помилка шаблону / рендерингу: клієнт отримує JSON-помилку, а НЕ напівпорожній PDF. */
    @ExceptionHandler(ReportRenderingException.class)
    public ResponseEntity<ProblemDetail> handleReportRendering(ReportRenderingException ex) {
        log.error("[reporting] document rendering failed", ex);
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR,
                "Не вдалося сформувати документ. Спробуйте пізніше або зверніться до адміністратора.");
        pd.setTitle("Document rendering failed");
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(pd);
    }
}
