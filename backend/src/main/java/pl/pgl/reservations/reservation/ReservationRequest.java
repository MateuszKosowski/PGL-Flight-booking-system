package pl.pgl.reservations.reservation;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import io.swagger.v3.oas.annotations.media.Schema;

/** Dane do utworzenia / modyfikacji rezerwacji. */
public record ReservationRequest(
        @NotNull(message = "Lot jest wymagany")
        Long flightId,

        @NotNull(message = "Pasażer jest wymagany")
        Long passengerId,

        @NotNull(message = "Numer miejsca jest wymagany")
        @Min(value = 1, message = "Numer miejsca musi być większy od 0")
        Integer seatNumber,

        @Schema(description = "Wersja rekordu z ostatniego odczytu - wymagana przy modyfikacji (PUT), ignorowana przy tworzeniu")
        Long version
) {
}
