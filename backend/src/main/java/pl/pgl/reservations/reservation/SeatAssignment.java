package pl.pgl.reservations.reservation;

/** Para (lot, zajęte miejsce) - projekcja używana przy liście lotów. */
public record SeatAssignment(Long flightId, Integer seatNumber) {
}
