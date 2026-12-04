package pl.pgl.reservations;

import java.time.LocalDateTime;

import org.springframework.test.util.ReflectionTestUtils;

import pl.pgl.reservations.flight.Flight;
import pl.pgl.reservations.flight.TripType;
import pl.pgl.reservations.passenger.Passenger;
import pl.pgl.reservations.reservation.Reservation;

/** Fabryka obiektów testowych z ustawionym id (normalnie nadaje je baza). */
public final class TestData {

    private TestData() {
    }

    public static Flight flight(Long id, String number, LocalDateTime departure, int seats) {
        Flight flight = new Flight(number, "Warszawa", "Londyn", departure, 120, TripType.ONE_WAY, seats);
        ReflectionTestUtils.setField(flight, "id", id);
        ReflectionTestUtils.setField(flight, "version", 0L);
        return flight;
    }

    public static Passenger passenger(Long id, String firstName, String lastName, String email) {
        Passenger passenger = new Passenger(firstName, lastName, email, "+48 600 100 200");
        ReflectionTestUtils.setField(passenger, "id", id);
        ReflectionTestUtils.setField(passenger, "version", 0L);
        return passenger;
    }

    public static Reservation reservation(Long id, String number, Flight flight, Passenger passenger, int seat) {
        Reservation reservation = new Reservation(number, flight, passenger, seat, LocalDateTime.now());
        ReflectionTestUtils.setField(reservation, "id", id);
        ReflectionTestUtils.setField(reservation, "version", 0L);
        return reservation;
    }
}
