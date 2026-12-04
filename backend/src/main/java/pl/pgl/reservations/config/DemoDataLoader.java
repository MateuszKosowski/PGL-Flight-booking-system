package pl.pgl.reservations.config;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import pl.pgl.reservations.flight.Flight;
import pl.pgl.reservations.flight.FlightRepository;
import pl.pgl.reservations.flight.TripType;
import pl.pgl.reservations.passenger.Passenger;
import pl.pgl.reservations.passenger.PassengerRepository;
import pl.pgl.reservations.reservation.Reservation;
import pl.pgl.reservations.reservation.ReservationNumberGenerator;
import pl.pgl.reservations.reservation.ReservationRepository;

/**
 * Wypełnia pustą bazę przykładowymi danymi, żeby od razu było co oglądać w UI.
 * Wyłączane właściwością app.demo-data.enabled=false (np. w testach).
 */
@Component
@ConditionalOnProperty(name = "app.demo-data.enabled", havingValue = "true")
public class DemoDataLoader implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataLoader.class);

    private final FlightRepository flights;
    private final PassengerRepository passengers;
    private final ReservationRepository reservations;
    private final ReservationNumberGenerator numberGenerator;
    private final Clock clock;

    public DemoDataLoader(FlightRepository flights, PassengerRepository passengers,
                          ReservationRepository reservations, ReservationNumberGenerator numberGenerator,
                          Clock clock) {
        this.flights = flights;
        this.passengers = passengers;
        this.reservations = reservations;
        this.numberGenerator = numberGenerator;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (flights.count() > 0) {
            return;
        }
        LocalDateTime today = LocalDateTime.now(clock).truncatedTo(ChronoUnit.DAYS);

        Flight waw = flights.save(new Flight("LO281", "Warszawa (WAW)", "Londyn (LHR)",
                today.plusDays(3).withHour(7).withMinute(15), 150, TripType.ROUND_TRIP, 30));
        Flight krk = flights.save(new Flight("LO3904", "Kraków (KRK)", "Warszawa (WAW)",
                today.plusDays(5).withHour(18).withMinute(40), 55, TripType.ONE_WAY, 20));
        flights.save(new Flight("LO27", "Warszawa (WAW)", "Nowy Jork (JFK)",
                today.plusDays(14).withHour(16).withMinute(5), 560, TripType.ROUND_TRIP, 40));
        Flight past = flights.save(new Flight("LO3803", "Gdańsk (GDN)", "Warszawa (WAW)",
                today.minusDays(2).withHour(9).withMinute(0), 50, TripType.ONE_WAY, 20));

        Passenger anna = passengers.save(new Passenger("Anna", "Nowak", "anna.nowak@example.com", "+48 600 100 200"));
        Passenger jan = passengers.save(new Passenger("Jan", "Kowalski", "jan.kowalski@example.com", "+48 501 222 333"));
        passengers.save(new Passenger("Maria", "Wiśniewska", "maria.wisniewska@example.com", "+48 692 444 555"));

        LocalDateTime now = LocalDateTime.now(clock);
        reservations.save(new Reservation(numberGenerator.generate(), waw, anna, 1, now));
        reservations.save(new Reservation(numberGenerator.generate(), waw, jan, 2, now));
        reservations.save(new Reservation(numberGenerator.generate(), krk, anna, 12, now));
        reservations.save(new Reservation(numberGenerator.generate(), past, jan, 5, now.minusDays(10)));

        log.info("Załadowano dane demonstracyjne: {} loty, {} pasażerów, {} rezerwacje",
                flights.count(), passengers.count(), reservations.count());
    }
}
