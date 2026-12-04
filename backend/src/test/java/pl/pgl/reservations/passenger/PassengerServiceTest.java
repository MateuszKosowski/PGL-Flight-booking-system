package pl.pgl.reservations.passenger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import pl.pgl.reservations.TestData;
import pl.pgl.reservations.common.ConflictException;
import pl.pgl.reservations.common.NotFoundException;
import pl.pgl.reservations.common.StaleVersionException;
import pl.pgl.reservations.reservation.ReservationRepository;

@ExtendWith(MockitoExtension.class)
class PassengerServiceTest {

    @Mock
    private PassengerRepository passengers;
    @Mock
    private ReservationRepository reservations;

    private PassengerService service;

    @BeforeEach
    void setUp() {
        service = new PassengerService(passengers, reservations);
    }

    @Test
    void createsPassengerWithTrimmedAndLowercasedEmail() {
        given(passengers.save(any(Passenger.class))).willAnswer(inv -> inv.getArgument(0));

        PassengerResponse response = service.create(
                new PassengerRequest(" Anna ", "Nowak", " Anna.Nowak@Example.COM ", "+48 600 100 200", 0L));

        assertThat(response.firstName()).isEqualTo("Anna");
        assertThat(response.email()).isEqualTo("anna.nowak@example.com");
    }

    @Test
    void rejectsDuplicateEmail() {
        given(passengers.existsByEmailIgnoreCase("anna@example.com")).willReturn(true);

        assertThatThrownBy(() -> service.create(
                new PassengerRequest("Anna", "Nowak", "ANNA@example.com", "+48 600 100 200", 0L)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("anna@example.com");
    }

    @Test
    void updatesPassengerData() {
        Passenger passenger = TestData.passenger(5L, "Anna", "Nowak", "anna@example.com");
        given(passengers.findById(5L)).willReturn(Optional.of(passenger));

        PassengerResponse response = service.update(5L,
                new PassengerRequest("Anna", "Kowalska", "anna.k@example.com", "+48 111 222 333", 0L));

        assertThat(response.lastName()).isEqualTo("Kowalska");
        assertThat(passenger.getEmail()).isEqualTo("anna.k@example.com");
    }

    @Test
    void rejectsUpdateBasedOnStaleVersion() {
        Passenger passenger = TestData.passenger(5L, "Anna", "Nowak", "anna@example.com");
        ReflectionTestUtils.setField(passenger, "version", 1L);
        given(passengers.findById(5L)).willReturn(Optional.of(passenger));

        assertThatThrownBy(() -> service.update(5L,
                new PassengerRequest("Anna", "Kowalska", "anna@example.com", "+48 600 100 200", 0L)))
                .isInstanceOf(StaleVersionException.class);
        assertThat(passenger.getLastName()).isEqualTo("Nowak");
    }

    @Test
    void refusesToDeletePassengerWithReservations() {
        Passenger passenger = TestData.passenger(5L, "Anna", "Nowak", "anna@example.com");
        given(passengers.findById(5L)).willReturn(Optional.of(passenger));
        given(reservations.countByPassengerId(5L)).willReturn(1L);

        assertThatThrownBy(() -> service.delete(5L)).isInstanceOf(ConflictException.class);
        verify(passengers, never()).delete(any());
    }

    @Test
    void throwsNotFoundForUnknownPassenger() {
        given(passengers.findById(42L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> service.findById(42L)).isInstanceOf(NotFoundException.class);
    }
}
