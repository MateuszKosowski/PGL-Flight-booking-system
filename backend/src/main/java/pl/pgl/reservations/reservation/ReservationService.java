package pl.pgl.reservations.reservation;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pl.pgl.reservations.common.BadRequestException;
import pl.pgl.reservations.common.ConflictException;
import pl.pgl.reservations.common.NotFoundException;
import pl.pgl.reservations.common.StaleVersionException;
import pl.pgl.reservations.flight.Flight;
import pl.pgl.reservations.flight.FlightRepository;
import pl.pgl.reservations.notification.ReservationCreatedEvent;
import pl.pgl.reservations.passenger.Passenger;
import pl.pgl.reservations.passenger.PassengerRepository;

@Service
@Transactional(readOnly = true)
public class ReservationService {

    private static final int MAX_NUMBER_ATTEMPTS = 10;

    private final ReservationRepository reservations;
    private final FlightRepository flights;
    private final PassengerRepository passengers;
    private final ReservationNumberGenerator numberGenerator;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public ReservationService(ReservationRepository reservations, FlightRepository flights,
                              PassengerRepository passengers, ReservationNumberGenerator numberGenerator,
                              ApplicationEventPublisher events, Clock clock) {
        this.reservations = reservations;
        this.flights = flights;
        this.passengers = passengers;
        this.numberGenerator = numberGenerator;
        this.events = events;
        this.clock = clock;
    }

    public List<ReservationResponse> findAll(Long flightId, Long passengerId) {
        List<Reservation> result;
        if (flightId != null && passengerId != null) {
            result = reservations.findAllByFlightIdOrderBySeatNumberAsc(flightId).stream()
                    .filter(r -> r.getPassenger().getId().equals(passengerId))
                    .toList();
        } else if (flightId != null) {
            result = reservations.findAllByFlightIdOrderBySeatNumberAsc(flightId);
        } else if (passengerId != null) {
            result = reservations.findAllByPassengerIdOrderByCreatedAtDesc(passengerId);
        } else {
            result = reservations.findAllByOrderByCreatedAtDesc();
        }
        LocalDateTime now = now();
        return result.stream().map(r -> ReservationResponse.from(r, now)).toList();
    }

    public ReservationResponse findById(Long id) {
        return ReservationResponse.from(getReservation(id), now());
    }

    public ReservationResponse findByNumber(String reservationNumber) {
        Reservation reservation = reservations.findByReservationNumber(reservationNumber.trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new NotFoundException("Rezerwacja " + reservationNumber + " nie istnieje"));
        return ReservationResponse.from(reservation, now());
    }

    /**
     * Tworzy rezerwację. Sprawdza, czy lot jeszcze się nie odbył, czy miejsce istnieje w samolocie
     * i czy nie zostało już wcześniej zarezerwowane. Po zatwierdzeniu transakcji wysyłany jest
     * mail do pasażera (zdarzenie {@link ReservationCreatedEvent}).
     */
    @Transactional
    public ReservationResponse create(ReservationRequest request) {
        Flight flight = getFlight(request.flightId());
        Passenger passenger = getPassenger(request.passengerId());
        int seat = request.seatNumber();
        LocalDateTime now = now();

        if (flight.hasDeparted(now)) {
            throw new ConflictException("Lot " + flight.getFlightNumber() + " już się odbył - nie można go zarezerwować");
        }
        validateSeatExists(flight, seat);
        if (reservations.existsByFlightIdAndSeatNumber(flight.getId(), seat)) {
            throw seatTaken(flight, seat);
        }
        if (reservations.existsByFlightIdAndPassengerId(flight.getId(), passenger.getId())) {
            throw new ConflictException("Pasażer " + passenger.getFullName()
                    + " ma już rezerwację na lot " + flight.getFlightNumber());
        }

        Reservation reservation = new Reservation(nextReservationNumber(), flight, passenger, seat, now);
        // saveAndFlush - ewentualne naruszenie unikalności (lot, miejsce) przy równoległych
        // żądaniach wychodzi od razu i zostaje zamienione na 409 przez GlobalExceptionHandler
        reservation = reservations.saveAndFlush(reservation);

        events.publishEvent(new ReservationCreatedEvent(
                reservation.getReservationNumber(),
                flight.getFlightNumber(),
                flight.getOrigin(),
                flight.getDestination(),
                flight.getDepartureTime(),
                seat,
                passenger.getFullName(),
                passenger.getEmail()));

        return ReservationResponse.from(reservation, now);
    }

    @Transactional
    public ReservationResponse update(Long id, ReservationRequest request) {
        Reservation reservation = getReservation(id);
        LocalDateTime now = now();
        if (reservation.getFlight().hasDeparted(now)) {
            throw new ConflictException("Nie można modyfikować rezerwacji na lot, który już się odbył");
        }
        StaleVersionException.check(reservation.getVersion(), request.version(), "Rezerwacja "
                + reservation.getReservationNumber()
                + " została w międzyczasie zmieniona przez kogoś innego. Odśwież dane i spróbuj ponownie.");

        Flight flight = Objects.equals(reservation.getFlight().getId(), request.flightId())
                ? reservation.getFlight()
                : getFlight(request.flightId());
        Passenger passenger = Objects.equals(reservation.getPassenger().getId(), request.passengerId())
                ? reservation.getPassenger()
                : getPassenger(request.passengerId());
        int seat = request.seatNumber();

        if (flight.hasDeparted(now)) {
            throw new ConflictException("Lot " + flight.getFlightNumber() + " już się odbył - nie można go zarezerwować");
        }
        validateSeatExists(flight, seat);
        if (reservations.existsByFlightIdAndSeatNumberAndIdNot(flight.getId(), seat, id)) {
            throw seatTaken(flight, seat);
        }
        if (reservations.existsByFlightIdAndPassengerIdAndIdNot(flight.getId(), passenger.getId(), id)) {
            throw new ConflictException("Pasażer " + passenger.getFullName()
                    + " ma już rezerwację na lot " + flight.getFlightNumber());
        }

        reservation.setFlight(flight);
        reservation.setPassenger(passenger);
        reservation.setSeatNumber(seat);
        reservations.flush();
        return ReservationResponse.from(reservation, now);
    }

    @Transactional
    public void delete(Long id) {
        reservations.delete(getReservation(id));
    }

    private void validateSeatExists(Flight flight, int seat) {
        if (!flight.hasSeat(seat)) {
            throw new BadRequestException("Miejsce nr " + seat + " nie istnieje w locie "
                    + flight.getFlightNumber() + " (dostępne miejsca: 1-" + flight.getTotalSeats() + ")");
        }
    }

    private static ConflictException seatTaken(Flight flight, int seat) {
        return new ConflictException("Miejsce nr " + seat + " w locie " + flight.getFlightNumber()
                + " jest już zarezerwowane");
    }

    private String nextReservationNumber() {
        for (int i = 0; i < MAX_NUMBER_ATTEMPTS; i++) {
            String candidate = numberGenerator.generate();
            if (!reservations.existsByReservationNumber(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Nie udało się wygenerować unikalnego numeru rezerwacji");
    }

    private Reservation getReservation(Long id) {
        return reservations.findWithDetailsById(id).orElseThrow(() -> NotFoundException.of("Rezerwacja", id));
    }

    private Flight getFlight(Long id) {
        return flights.findById(id).orElseThrow(() -> NotFoundException.of("Lot", id));
    }

    private Passenger getPassenger(Long id) {
        return passengers.findById(id).orElseThrow(() -> NotFoundException.of("Pasażer", id));
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);
    }
}
