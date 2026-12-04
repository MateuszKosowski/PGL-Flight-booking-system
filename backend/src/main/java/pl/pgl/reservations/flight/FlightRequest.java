package pl.pgl.reservations.flight;

import java.time.LocalDateTime;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import io.swagger.v3.oas.annotations.media.Schema;

/** Dane do utworzenia / modyfikacji lotu. */
public record FlightRequest(
        @NotBlank(message = "Numer lotu jest wymagany")
        @Pattern(regexp = "(?i)^[A-Z0-9]{2}\\d{1,4}$",
                message = "Numer lotu musi mieć format np. LO123 (2 znaki linii + 1-4 cyfry)")
        String flightNumber,

        @NotBlank(message = "Miejsce wylotu jest wymagane")
        @Size(max = 100, message = "Miejsce wylotu może mieć maks. 100 znaków")
        @Pattern(regexp = PLACE_PATTERN, message = PLACE_MESSAGE)
        String origin,

        @NotBlank(message = "Miejsce przylotu jest wymagane")
        @Size(max = 100, message = "Miejsce przylotu może mieć maks. 100 znaków")
        @Pattern(regexp = PLACE_PATTERN, message = PLACE_MESSAGE)
        String destination,

        @NotNull(message = "Data i godzina wylotu są wymagane")
        @Future(message = "Data wylotu musi być w przyszłości")
        LocalDateTime departureTime,

        @NotNull(message = "Czas trwania lotu jest wymagany")
        @Min(value = 1, message = "Czas trwania lotu musi wynosić co najmniej 1 minutę")
        @Max(value = 1440, message = "Czas trwania lotu nie może przekraczać 24 godzin")
        Integer durationMinutes,

        @NotNull(message = "Rodzaj lotu jest wymagany (ONE_WAY lub ROUND_TRIP)")
        TripType tripType,

        @NotNull(message = "Liczba miejsc jest wymagana")
        @Min(value = 1, message = "Samolot musi mieć co najmniej 1 miejsce")
        @Max(value = 1000, message = "Liczba miejsc nie może przekraczać 1000")
        Integer totalSeats,

        @Schema(description = "Wersja rekordu z ostatniego odczytu - wymagana przy modyfikacji (PUT), ignorowana przy tworzeniu")
        Long version
) {

    /** Litery (także polskie), cyfry, spacje i typowa interpunkcja nazw lotnisk, np. "Warszawa (WAW)". */
    static final String PLACE_PATTERN = "^[\\p{L}0-9 ().,'’/-]+$";
    static final String PLACE_MESSAGE = "Dozwolone są litery, cyfry, spacje oraz znaki ( ) . , ' / -";
}
