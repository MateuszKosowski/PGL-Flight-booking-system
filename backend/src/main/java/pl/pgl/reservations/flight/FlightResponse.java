package pl.pgl.reservations.flight;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Lot zwracany przez API. {@code reservedSeats} to numery miejsc przypisanych do rezerwacji.
 */
public record FlightResponse(
        Long id,
        String flightNumber,
        String origin,
        String destination,
        LocalDateTime departureTime,
        int durationMinutes,
        TripType tripType,
        int totalSeats,
        List<Integer> reservedSeats,
        int availableSeats,
        boolean departed,
        Long version
) {

    static FlightResponse from(Flight flight, List<Integer> reservedSeats, LocalDateTime now) {
        return new FlightResponse(
                flight.getId(),
                flight.getFlightNumber(),
                flight.getOrigin(),
                flight.getDestination(),
                flight.getDepartureTime(),
                flight.getDurationMinutes(),
                flight.getTripType(),
                flight.getTotalSeats(),
                reservedSeats,
                flight.getTotalSeats() - reservedSeats.size(),
                flight.hasDeparted(now),
                flight.getVersion());
    }
}
