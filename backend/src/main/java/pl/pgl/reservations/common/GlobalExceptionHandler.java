package pl.pgl.reservations.common;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.lang.NonNull;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.beans.TypeMismatchException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Zamienia wyjątki na odpowiedzi w formacie RFC 9457 (application/problem+json).
 * <p>
 * Dziedziczy po {@link ResponseEntityExceptionHandler}, więc wszystkie standardowe błędy Spring MVC
 * (415 zły Content-Type, 405 zła metoda, 404 nieznany adres, 400 zły parametr...) dostają poprawny kod HTTP.
 * Najczęstsze z nich mają komunikaty po polsku. Błędy walidacji pól trafiają do właściwości
 * "errors" (pole -> komunikat).
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private static final Set<String> REQUIRED_CODES = Set.of("NotBlank", "NotNull");

    @ExceptionHandler(NotFoundException.class)
    ProblemDetail handleNotFound(NotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, "Nie znaleziono", ex.getMessage());
    }

    @ExceptionHandler(ConflictException.class)
    ProblemDetail handleConflict(ConflictException ex) {
        return problem(HttpStatus.CONFLICT, "Konflikt", ex.getMessage());
    }

    /** Klient wysłał zmiany na podstawie nieaktualnej wersji rekordu. */
    @ExceptionHandler(StaleVersionException.class)
    ProblemDetail handleStaleVersion(StaleVersionException ex) {
        return staleVersion(ex.getMessage());
    }

    /**
     * To samo, ale wykryte przez JPA przy zapisie: dwa żądania z tą samą (aktualną) wersją
     * przeszły sprawdzenie w serwisie w tym samym momencie i drugie przegrało przy UPDATE ... WHERE version = ?.
     */
    @ExceptionHandler(OptimisticLockingFailureException.class)
    ProblemDetail handleOptimisticLock(OptimisticLockingFailureException ex) {
        log.info("Konflikt wersji przy zapisie: {}", ex.getMessage());
        return staleVersion("Dane zostały w międzyczasie zmienione przez kogoś innego. Odśwież je i spróbuj ponownie.");
    }

    @ExceptionHandler(BadRequestException.class)
    ProblemDetail handleBadRequest(BadRequestException ex) {
        return problem(HttpStatus.BAD_REQUEST, "Nieprawidłowe dane", ex.getMessage());
    }

    /**
     * Ostatnia linia obrony przed wyścigiem: dwie równoczesne rezerwacje tego samego miejsca
     * przechodzą sprawdzenie w serwisie, ale druga zatrzymuje się na unikalnym indeksie w bazie.
     */
    @ExceptionHandler({DataIntegrityViolationException.class, ConcurrencyFailureException.class})
    ProblemDetail handleIntegrity(RuntimeException ex) {
        log.warn("Konflikt zapisu w bazie: {}", ex.getMessage());
        return problem(HttpStatus.CONFLICT, "Konflikt",
                "Dane zostały w międzyczasie zmienione (np. miejsce zostało właśnie zarezerwowane). Odśwież i spróbuj ponownie.");
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail handleOther(Exception ex) {
        log.error("Nieobsłużony błąd", ex);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Błąd serwera", "Wystąpił nieoczekiwany błąd");
    }

    // ---- standardowe wyjątki Spring MVC: polskie komunikaty ----

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(@NonNull MethodArgumentNotValidException ex,
            @NonNull HttpHeaders headers, @NonNull HttpStatusCode status, @NonNull WebRequest request) {
        // Jedno pole może łamać kilka reguł (np. puste pole: @NotBlank i @Pattern). Pokazujemy jeden komunikat,
        // a "pole wymagane" ma pierwszeństwo - kolejność naruszeń zwracana przez walidator nie jest określona.
        Map<String, String> errors = new LinkedHashMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            if (REQUIRED_CODES.contains(error.getCode())) {
                errors.put(error.getField(), error.getDefaultMessage());
            } else {
                errors.putIfAbsent(error.getField(), error.getDefaultMessage());
            }
        }
        ProblemDetail body = problem(HttpStatus.BAD_REQUEST, "Błąd walidacji", "Formularz zawiera niepoprawne dane");
        body.setProperty("errors", errors);
        return ResponseEntity.badRequest().body(body);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(@NonNull HttpMessageNotReadableException ex,
            @NonNull HttpHeaders headers, @NonNull HttpStatusCode status, @NonNull WebRequest request) {
        return ResponseEntity.badRequest().body(problem(HttpStatus.BAD_REQUEST, "Nieprawidłowe dane",
                "Nie udało się odczytać treści żądania - sprawdź format JSON i typy pól "
                        + "(daty w formacie RRRR-MM-DDTGG:MM, liczby całkowite, typ lotu ONE_WAY lub ROUND_TRIP)"));
    }

    @Override
    protected ResponseEntity<Object> handleTypeMismatch(@NonNull TypeMismatchException ex,
            @NonNull HttpHeaders headers, @NonNull HttpStatusCode status, @NonNull WebRequest request) {
        String name = ex instanceof MethodArgumentTypeMismatchException m ? m.getName() : ex.getPropertyName();
        return ResponseEntity.badRequest().body(problem(HttpStatus.BAD_REQUEST, "Nieprawidłowe dane",
                "Nieprawidłowa wartość parametru '" + name + "'"));
    }

    @Override
    protected ResponseEntity<Object> handleHttpMediaTypeNotSupported(@NonNull HttpMediaTypeNotSupportedException ex,
            @NonNull HttpHeaders headers, @NonNull HttpStatusCode status, @NonNull WebRequest request) {
        return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE).headers(headers).body(problem(
                HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Nieobsługiwany format", "Treść żądania musi być w formacie JSON (application/json)"));
    }

    @Override
    protected ResponseEntity<Object> handleHttpRequestMethodNotSupported(@NonNull HttpRequestMethodNotSupportedException ex,
            @NonNull HttpHeaders headers, @NonNull HttpStatusCode status, @NonNull WebRequest request) {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).headers(headers).body(problem(
                HttpStatus.METHOD_NOT_ALLOWED, "Metoda niedozwolona", "Metoda " + ex.getMethod() + " nie jest obsługiwana pod tym adresem"));
    }

    @Override
    protected ResponseEntity<Object> handleNoResourceFoundException(@NonNull NoResourceFoundException ex,
            @NonNull HttpHeaders headers, @NonNull HttpStatusCode status, @NonNull WebRequest request) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(problem(HttpStatus.NOT_FOUND, "Nie znaleziono",
                "Nie ma takiego adresu"));
    }

    private static ProblemDetail staleVersion(String detail) {
        ProblemDetail problem = problem(HttpStatus.CONFLICT, "Nieaktualne dane", detail);
        problem.setProperty("code", StaleVersionException.CODE);
        return problem;
    }

    private static ProblemDetail problem(HttpStatus status, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        return problem;
    }
}
