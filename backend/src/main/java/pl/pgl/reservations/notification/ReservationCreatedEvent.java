package pl.pgl.reservations.notification;

import java.time.LocalDateTime;

/**
 * Zdarzenie publikowane po utworzeniu rezerwacji. Zawiera kopię danych potrzebnych do maila,
 * dzięki czemu wysyłka (asynchroniczna, po commicie) nie potrzebuje sesji JPA.
 */
public record ReservationCreatedEvent(
        String reservationNumber,
        String flightNumber,
        String origin,
        String destination,
        LocalDateTime departureTime,
        int seatNumber,
        String passengerFullName,
        String passengerEmail
) {
}
