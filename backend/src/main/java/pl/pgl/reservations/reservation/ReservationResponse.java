package pl.pgl.reservations.reservation;

import java.time.LocalDateTime;

import pl.pgl.reservations.flight.Flight;
import pl.pgl.reservations.passenger.Passenger;

/**
 * Rezerwacja zwracana przez API - zawiera wszystkie pola wymagane w treści zadania:
 * numer rezerwacji, numer lotu, miejsce, imię i nazwisko, email, telefon pasażera
 * oraz informację, czy wylot już się odbył.
 */
public record ReservationResponse(
        Long id,
        String reservationNumber,
        Long flightId,
        String flightNumber,
        String origin,
        String destination,
        LocalDateTime departureTime,
        int seatNumber,
        Long passengerId,
        String passengerFullName,
        String passengerEmail,
        String passengerPhone,
        boolean departed,
        LocalDateTime createdAt,
        Long version
) {

    static ReservationResponse from(Reservation reservation, LocalDateTime now) {
        Flight flight = reservation.getFlight();
        Passenger passenger = reservation.getPassenger();
        return new ReservationResponse(
                reservation.getId(),
                reservation.getReservationNumber(),
                flight.getId(),
                flight.getFlightNumber(),
                flight.getOrigin(),
                flight.getDestination(),
                flight.getDepartureTime(),
                reservation.getSeatNumber(),
                passenger.getId(),
                passenger.getFullName(),
                passenger.getEmail(),
                passenger.getPhone(),
                flight.hasDeparted(now),
                reservation.getCreatedAt(),
                reservation.getVersion());
    }
}
