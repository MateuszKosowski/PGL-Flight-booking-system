package pl.pgl.reservations.flight;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pl.pgl.reservations.common.BadRequestException;
import pl.pgl.reservations.common.ConflictException;
import pl.pgl.reservations.common.NotFoundException;
import pl.pgl.reservations.common.StaleVersionException;
import pl.pgl.reservations.reservation.ReservationRepository;
import pl.pgl.reservations.reservation.SeatAssignment;

@Service
@Transactional(readOnly = true)
public class FlightService {

    private final FlightRepository flights;
    private final ReservationRepository reservations;
    private final Clock clock;

    public FlightService(FlightRepository flights, ReservationRepository reservations, Clock clock) {
        this.flights = flights;
        this.reservations = reservations;
        this.clock = clock;
    }

    public List<FlightResponse> findAll() {
        Map<Long, List<Integer>> seatsByFlight = reservations.findAllSeatAssignments().stream()
                .collect(Collectors.groupingBy(SeatAssignment::flightId,
                        Collectors.mapping(SeatAssignment::seatNumber, Collectors.toList())));
        LocalDateTime now = now();
        return flights.findAllByOrderByDepartureTimeAsc().stream()
                .map(f -> FlightResponse.from(f, sorted(seatsByFlight.getOrDefault(f.getId(), List.of())), now))
                .toList();
    }

    public FlightResponse findById(Long id) {
        return toResponse(getFlight(id));
    }

    @Transactional
    public FlightResponse create(FlightRequest request) {
        String number = normalizeNumber(request.flightNumber());
        validateRoute(request);
        if (flights.existsByFlightNumber(number)) {
            throw new ConflictException("Lot o numerze " + number + " już istnieje");
        }
        Flight flight = new Flight(number, request.origin().trim(), request.destination().trim(),
                request.departureTime(), request.durationMinutes(), request.tripType(), request.totalSeats());
        return toResponse(flights.save(flight));
    }

    @Transactional
    public FlightResponse update(Long id, FlightRequest request) {
        Flight flight = getFlight(id);
        if (flight.hasDeparted(now())) {
            throw new ConflictException("Lot " + flight.getFlightNumber() + " już się odbył - nie można go modyfikować");
        }
        StaleVersionException.check(flight.getVersion(), request.version(), "Lot " + flight.getFlightNumber()
                + " został w międzyczasie zmieniony przez kogoś innego. Odśwież dane i spróbuj ponownie.");
        String number = normalizeNumber(request.flightNumber());
        validateRoute(request);
        if (flights.existsByFlightNumberAndIdNot(number, id)) {
            throw new ConflictException("Lot o numerze " + number + " już istnieje");
        }
        Integer highestReservedSeat = reservations.findMaxSeatNumberByFlightId(id);
        if (highestReservedSeat != null && request.totalSeats() < highestReservedSeat) {
            throw new ConflictException("Nie można zmniejszyć liczby miejsc do " + request.totalSeats()
                    + " - miejsce nr " + highestReservedSeat + " jest zarezerwowane");
        }
        flight.setFlightNumber(number);
        flight.setOrigin(request.origin().trim());
        flight.setDestination(request.destination().trim());
        flight.setDepartureTime(request.departureTime());
        flight.setDurationMinutes(request.durationMinutes());
        flight.setTripType(request.tripType());
        flight.setTotalSeats(request.totalSeats());
        flights.flush(); // zapis teraz: wersja w odpowiedzi jest już nowa, a konflikt wersji wychodzi jako 409
        return toResponse(flight);
    }

    @Transactional
    public void delete(Long id) {
        Flight flight = getFlight(id);
        long count = reservations.countByFlightId(id);
        if (count > 0) {
            throw new ConflictException("Nie można usunąć lotu " + flight.getFlightNumber()
                    + " - ma " + count + " rezerwacj(e). Najpierw anuluj rezerwacje.");
        }
        flights.delete(flight);
    }

    private Flight getFlight(Long id) {
        return flights.findById(id).orElseThrow(() -> NotFoundException.of("Lot", id));
    }

    private FlightResponse toResponse(Flight flight) {
        List<Integer> seats = flight.getId() == null
                ? List.of()
                : sorted(reservations.findSeatNumbersByFlightId(flight.getId()));
        return FlightResponse.from(flight, seats, now());
    }

    private static void validateRoute(FlightRequest request) {
        if (request.origin().trim().equalsIgnoreCase(request.destination().trim())) {
            throw new BadRequestException("Miejsce wylotu i przylotu nie mogą być takie same");
        }
    }

    private static String normalizeNumber(String flightNumber) {
        return flightNumber.trim().toUpperCase(Locale.ROOT);
    }

    private static List<Integer> sorted(List<Integer> seats) {
        return seats.stream().sorted().toList();
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }
}
