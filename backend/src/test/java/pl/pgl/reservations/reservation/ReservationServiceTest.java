package pl.pgl.reservations.reservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import pl.pgl.reservations.TestData;
import pl.pgl.reservations.common.BadRequestException;
import pl.pgl.reservations.common.ConflictException;
import pl.pgl.reservations.common.NotFoundException;
import pl.pgl.reservations.common.StaleVersionException;
import pl.pgl.reservations.flight.Flight;
import pl.pgl.reservations.flight.FlightRepository;
import pl.pgl.reservations.notification.ReservationCreatedEvent;
import pl.pgl.reservations.passenger.Passenger;
import pl.pgl.reservations.passenger.PassengerRepository;

@ExtendWith(MockitoExtension.class)
class ReservationServiceTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-06-01T10:00:00Z"), ZoneOffset.UTC);
    private static final LocalDateTime NOW = LocalDateTime.now(CLOCK);

    @Mock
    private ReservationRepository reservations;
    @Mock
    private FlightRepository flights;
    @Mock
    private PassengerRepository passengers;
    @Mock
    private ReservationNumberGenerator numberGenerator;
    @Mock
    private ApplicationEventPublisher events;

    private ReservationService service;
    private Flight flight;
    private Passenger passenger;

    @BeforeEach
    void setUp() {
        service = new ReservationService(reservations, flights, passengers, numberGenerator, events, CLOCK);
        flight = TestData.flight(1L, "LO123", NOW.plusDays(1), 10);
        passenger = TestData.passenger(2L, "Anna", "Nowak", "anna@example.com");
    }

    @Test
    void createsReservationAndPublishesMailEvent() {
        givenFlightAndPassengerExist();
        given(numberGenerator.generate()).willReturn("PGL-ABC234");
        given(reservations.saveAndFlush(any(Reservation.class))).willAnswer(inv -> inv.getArgument(0));

        ReservationResponse response = service.create(new ReservationRequest(1L, 2L, 5, 0L));

        assertThat(response.reservationNumber()).isEqualTo("PGL-ABC234");
        assertThat(response.flightNumber()).isEqualTo("LO123");
        assertThat(response.seatNumber()).isEqualTo(5);
        assertThat(response.passengerFullName()).isEqualTo("Anna Nowak");
        assertThat(response.passengerEmail()).isEqualTo("anna@example.com");
        assertThat(response.passengerPhone()).isEqualTo("+48 600 100 200");
        assertThat(response.departed()).isFalse();

        ArgumentCaptor<ReservationCreatedEvent> event = ArgumentCaptor.forClass(ReservationCreatedEvent.class);
        verify(events).publishEvent(event.capture());
        assertThat(event.getValue().reservationNumber()).isEqualTo("PGL-ABC234");
        assertThat(event.getValue().flightNumber()).isEqualTo("LO123");
        assertThat(event.getValue().departureTime()).isEqualTo(NOW.plusDays(1));
        assertThat(event.getValue().passengerEmail()).isEqualTo("anna@example.com");
    }

    @Test
    void rejectsSeatThatIsAlreadyReserved() {
        givenFlightAndPassengerExist();
        given(reservations.existsByFlightIdAndSeatNumber(1L, 5)).willReturn(true);

        assertThatThrownBy(() -> service.create(new ReservationRequest(1L, 2L, 5, 0L)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Miejsce nr 5")
                .hasMessageContaining("jest już zarezerwowane");

        verify(reservations, never()).saveAndFlush(any());
        verifyNoInteractions(events);
    }

    @Test
    void rejectsSeatThatDoesNotExistInAircraft() {
        givenFlightAndPassengerExist();

        assertThatThrownBy(() -> service.create(new ReservationRequest(1L, 2L, 11, 0L)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("1-10");
    }

    @Test
    void rejectsReservationForFlightThatAlreadyDeparted() {
        flight = TestData.flight(1L, "LO123", NOW.minusHours(1), 10);
        givenFlightAndPassengerExist();

        assertThatThrownBy(() -> service.create(new ReservationRequest(1L, 2L, 5, 0L)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("już się odbył");
    }

    @Test
    void rejectsSecondSeatForSamePassengerOnSameFlight() {
        givenFlightAndPassengerExist();
        given(reservations.existsByFlightIdAndPassengerId(1L, 2L)).willReturn(true);

        assertThatThrownBy(() -> service.create(new ReservationRequest(1L, 2L, 5, 0L)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("ma już rezerwację");
    }

    @Test
    void throwsNotFoundForUnknownFlight() {
        given(flights.findById(99L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(new ReservationRequest(99L, 2L, 5, 0L)))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Lot o id 99");
    }

    @Test
    void updateRejectsSeatTakenByAnotherReservation() {
        Reservation existing = TestData.reservation(7L, "PGL-AAAAAA", flight, passenger, 3);
        given(reservations.findWithDetailsById(7L)).willReturn(Optional.of(existing));
        given(reservations.existsByFlightIdAndSeatNumberAndIdNot(1L, 4, 7L)).willReturn(true);

        assertThatThrownBy(() -> service.update(7L, new ReservationRequest(1L, 2L, 4, 0L)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Miejsce nr 4");
        assertThat(existing.getSeatNumber()).isEqualTo(3);
    }

    @Test
    void updateChangesSeatWhenFree() {
        Reservation existing = TestData.reservation(7L, "PGL-AAAAAA", flight, passenger, 3);
        given(reservations.findWithDetailsById(7L)).willReturn(Optional.of(existing));

        ReservationResponse response = service.update(7L, new ReservationRequest(1L, 2L, 8, 0L));

        assertThat(response.seatNumber()).isEqualTo(8);
        assertThat(existing.getSeatNumber()).isEqualTo(8);
    }

    @Test
    void updateRejectsStaleVersion() {
        Reservation existing = TestData.reservation(7L, "PGL-AAAAAA", flight, passenger, 3);
        ReflectionTestUtils.setField(existing, "version", 2L);
        given(reservations.findWithDetailsById(7L)).willReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.update(7L, new ReservationRequest(1L, 2L, 8, 1L)))
                .isInstanceOf(StaleVersionException.class)
                .hasMessageContaining("PGL-AAAAAA");
        assertThat(existing.getSeatNumber()).isEqualTo(3);
    }

    @Test
    void updateRejectsReservationOfDepartedFlight() {
        Flight departed = TestData.flight(1L, "LO123", NOW.minusDays(1), 10);
        Reservation existing = TestData.reservation(7L, "PGL-AAAAAA", departed, passenger, 3);
        given(reservations.findWithDetailsById(7L)).willReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.update(7L, new ReservationRequest(1L, 2L, 4, 0L)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("już się odbył");
    }

    @Test
    void marksReservationAsDepartedAfterDepartureTime() {
        Flight departed = TestData.flight(1L, "LO123", NOW.minusMinutes(1), 10);
        Reservation existing = TestData.reservation(7L, "PGL-AAAAAA", departed, passenger, 3);
        given(reservations.findWithDetailsById(7L)).willReturn(Optional.of(existing));

        assertThat(service.findById(7L).departed()).isTrue();
    }

    private void givenFlightAndPassengerExist() {
        given(flights.findById(1L)).willReturn(Optional.of(flight));
        given(passengers.findById(2L)).willReturn(Optional.of(passenger));
    }
}
