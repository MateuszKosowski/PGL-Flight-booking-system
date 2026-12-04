package pl.pgl.reservations.flight;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import pl.pgl.reservations.TestData;
import pl.pgl.reservations.common.BadRequestException;
import pl.pgl.reservations.common.ConflictException;
import pl.pgl.reservations.common.StaleVersionException;
import pl.pgl.reservations.reservation.ReservationRepository;
import pl.pgl.reservations.reservation.SeatAssignment;

@ExtendWith(MockitoExtension.class)
class FlightServiceTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-06-01T10:00:00Z"), ZoneOffset.UTC);
    private static final LocalDateTime NOW = LocalDateTime.now(CLOCK);

    @Mock
    private FlightRepository flights;
    @Mock
    private ReservationRepository reservations;

    private FlightService service;

    @BeforeEach
    void setUp() {
        service = new FlightService(flights, reservations, CLOCK);
    }

    @Test
    void createsFlightWithNormalizedNumber() {
        given(flights.save(any(Flight.class))).willAnswer(inv -> inv.getArgument(0));

        FlightResponse response = service.create(request(" lo123 ", "Warszawa", "Londyn", 30));

        assertThat(response.flightNumber()).isEqualTo("LO123");
        assertThat(response.totalSeats()).isEqualTo(30);
        assertThat(response.availableSeats()).isEqualTo(30);
        assertThat(response.reservedSeats()).isEmpty();
        assertThat(response.departed()).isFalse();
    }

    @Test
    void rejectsDuplicateFlightNumber() {
        given(flights.existsByFlightNumber("LO123")).willReturn(true);

        assertThatThrownBy(() -> service.create(request("LO123", "Warszawa", "Londyn", 30)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("LO123");
        verify(flights, never()).save(any());
    }

    @Test
    void rejectsSameOriginAndDestination() {
        assertThatThrownBy(() -> service.create(request("LO123", "Warszawa", " warszawa", 30)))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void rejectsReducingSeatsBelowHighestReservedSeat() {
        Flight flight = TestData.flight(1L, "LO123", NOW.plusDays(2), 30);
        given(flights.findById(1L)).willReturn(Optional.of(flight));
        given(reservations.findMaxSeatNumberByFlightId(1L)).willReturn(8);

        assertThatThrownBy(() -> service.update(1L, request("LO123", "Warszawa", "Londyn", 5)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("miejsce nr 8");
        assertThat(flight.getTotalSeats()).isEqualTo(30);
    }

    @Test
    void rejectsModifyingFlightThatAlreadyDeparted() {
        Flight flight = TestData.flight(1L, "LO123", NOW.minusHours(1), 30);
        given(flights.findById(1L)).willReturn(Optional.of(flight));

        assertThatThrownBy(() -> service.update(1L, request("LO123", "Warszawa", "Londyn", 30)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("już się odbył");
    }

    @Test
    void rejectsUpdateBasedOnStaleVersion() {
        Flight flight = TestData.flight(1L, "LO123", NOW.plusDays(2), 30);
        ReflectionTestUtils.setField(flight, "version", 4L); // ktoś w międzyczasie zapisał zmiany
        given(flights.findById(1L)).willReturn(Optional.of(flight));
        FlightRequest staleRequest = new FlightRequest("LO123", "Warszawa", "Paryż", NOW.plusDays(2), 120,
                TripType.ONE_WAY, 30, 3L);

        assertThatThrownBy(() -> service.update(1L, staleRequest))
                .isInstanceOf(StaleVersionException.class)
                .hasMessageContaining("został w międzyczasie zmieniony");
        assertThat(flight.getDestination()).isEqualTo("Londyn");
    }

    @Test
    void rejectsUpdateWithoutVersion() {
        Flight flight = TestData.flight(1L, "LO123", NOW.plusDays(2), 30);
        given(flights.findById(1L)).willReturn(Optional.of(flight));
        FlightRequest noVersion = new FlightRequest("LO123", "Warszawa", "Paryż", NOW.plusDays(2), 120,
                TripType.ONE_WAY, 30, null);

        assertThatThrownBy(() -> service.update(1L, noVersion))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("version");
    }

    @Test
    void refusesToDeleteFlightWithReservations() {
        Flight flight = TestData.flight(1L, "LO123", NOW.plusDays(2), 30);
        given(flights.findById(1L)).willReturn(Optional.of(flight));
        given(reservations.countByFlightId(1L)).willReturn(2L);

        assertThatThrownBy(() -> service.delete(1L)).isInstanceOf(ConflictException.class);
        verify(flights, never()).delete(any());
    }

    @Test
    void deletesFlightWithoutReservations() {
        Flight flight = TestData.flight(1L, "LO123", NOW.plusDays(2), 30);
        given(flights.findById(1L)).willReturn(Optional.of(flight));

        service.delete(1L);

        verify(flights).delete(flight);
    }

    @Test
    void listsFlightsWithReservedSeatsAndDepartureStatus() {
        Flight upcoming = TestData.flight(1L, "LO1", NOW.plusHours(3), 10);
        Flight past = TestData.flight(2L, "LO2", NOW.minusHours(3), 10);
        given(flights.findAllByOrderByDepartureTimeAsc()).willReturn(List.of(past, upcoming));
        given(reservations.findAllSeatAssignments()).willReturn(List.of(
                new SeatAssignment(1L, 7), new SeatAssignment(1L, 2), new SeatAssignment(2L, 1)));

        List<FlightResponse> result = service.findAll();

        assertThat(result).extracting(FlightResponse::flightNumber).containsExactly("LO2", "LO1");
        FlightResponse lo1 = result.get(1);
        assertThat(lo1.reservedSeats()).containsExactly(2, 7);
        assertThat(lo1.availableSeats()).isEqualTo(8);
        assertThat(lo1.departed()).isFalse();
        assertThat(result.get(0).departed()).isTrue();
    }

    private static FlightRequest request(String number, String origin, String destination, int seats) {
        return new FlightRequest(number, origin, destination, NOW.plusDays(2), 120, TripType.ROUND_TRIP, seats, 0L);
    }
}
