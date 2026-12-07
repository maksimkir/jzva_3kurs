package com.example.library.idempotency;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * ЛР10 — заголовок {@code Idempotency-Key} для POST-ендпоінтів зі списку {@code library.idempotency.paths}
 * (тут — {@code POST /api/books}, створення книги). Контролер про це не знає.
 * <ul>
 *   <li>без заголовка — звичайна обробка;</li>
 *   <li>перший запит з ключем — обробляється, відповідь зберігається;</li>
 *   <li>повтор з тим самим ключем того ж користувача — та сама збережена відповідь (+ {@code Idempotent-Replayed: true}),
 *       контролер не викликається, нова книга не створюється;</li>
 *   <li>ключ прив'язаний до користувача: той самий ключ від іншого користувача — окремий запит;</li>
 *   <li>відповідь 5xx не зберігається — клієнт може повторити;</li>
 *   <li>той самий ключ з іншим тілом -> 422; поки перший запит ще обробляється -> 409.</li>
 * </ul>
 * Працює після Spring Security (порядок фільтра за замовчуванням нижчий), тому користувач уже відомий.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class IdempotencyFilter extends OncePerRequestFilter {

    public static final String HEADER = "Idempotency-Key";
    public static final String REPLAYED_HEADER = "Idempotent-Replayed";
    private static final int MAX_KEY_LENGTH = 255;

    private final IdempotencyService service;
    private final IdempotencyProperties properties;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !"POST".equals(request.getMethod())
                || request.getHeader(HEADER) == null
                || !properties.paths().contains(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String key = request.getHeader(HEADER).trim();
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (key.isEmpty() || key.length() > MAX_KEY_LENGTH || auth == null) {
            problem(response, HttpStatus.BAD_REQUEST, HEADER + " must be 1.." + MAX_KEY_LENGTH + " characters");
            return;
        }
        String username = auth.getName();
        byte[] body = request.getInputStream().readAllBytes();
        IdempotencyService.Reservation reservation =
                service.reserve(username, key, hash(request.getMethod(), request.getRequestURI(), body));

        switch (reservation.kind()) {
            case REPLAY -> {
                replay(response, reservation.record());
                log.info("[idempotency] {} replayed stored response for key '{}'", username, key);
                return;
            }
            case IN_PROGRESS -> {
                problem(response, HttpStatus.CONFLICT, "Запит з цим " + HEADER + " ще обробляється — повторіть пізніше");
                return;
            }
            case MISMATCH -> {
                problem(response, HttpStatus.UNPROCESSABLE_ENTITY, HEADER + " вже використано для іншого запиту");
                return;
            }
            case NEW -> {
                // обробляємо нижче
            }
        }

        ContentCachingResponseWrapper cachingResponse = new ContentCachingResponseWrapper(response);
        boolean stored = false;
        try {
            chain.doFilter(new CachedBodyRequest(request, body), cachingResponse);
            int status = cachingResponse.getStatus();
            if (status < 500) {
                service.complete(reservation.record().getId(), status, cachingResponse.getContentType(),
                        new String(cachingResponse.getContentAsByteArray(), StandardCharsets.UTF_8));
                stored = true;
                log.info("[idempotency] {} key '{}': response {} stored", username, key, status);
            }
        } finally {
            if (!stored) { // 5xx або виняток — нічого не зберігаємо, ключ вільний для повтору
                service.release(reservation.record().getId());
                log.warn("[idempotency] {} key '{}': response not stored (5xx or error)", username, key);
            }
            cachingResponse.copyBodyToResponse();
        }
    }

    private static void replay(HttpServletResponse response, IdempotencyRecord record) throws IOException {
        response.setStatus(record.getResponseStatus());
        response.setHeader(REPLAYED_HEADER, "true");
        if (record.getResponseContentType() != null) {
            response.setContentType(record.getResponseContentType());
        }
        if (record.getResponseBody() != null) {
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.getOutputStream().write(record.getResponseBody().getBytes(StandardCharsets.UTF_8));
        }
    }

    private static void problem(HttpServletResponse response, HttpStatus status, String detail) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"status\":" + status.value() + ",\"detail\":\"" + detail.replace("\"", "'") + "\"}");
    }

    static String hash(String method, String uri, byte[] body) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update((method + " " + uri + "\n").getBytes(StandardCharsets.UTF_8));
            digest.update(body);
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Тіло вже прочитане (для хешу) — віддаємо його контролеру ще раз. */
    static final class CachedBodyRequest extends HttpServletRequestWrapper {
        private final byte[] body;

        CachedBodyRequest(HttpServletRequest request, byte[] body) {
            super(request);
            this.body = body;
        }

        @Override
        public ServletInputStream getInputStream() {
            ByteArrayInputStream in = new ByteArrayInputStream(body);
            return new ServletInputStream() {
                @Override
                public boolean isFinished() {
                    return in.available() == 0;
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setReadListener(ReadListener listener) {
                    throw new UnsupportedOperationException();
                }

                @Override
                public int read() {
                    return in.read();
                }

                @Override
                public int read(byte[] b, int off, int len) {
                    return in.read(b, off, len);
                }
            };
        }
    }
}
