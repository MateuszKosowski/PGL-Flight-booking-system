package pl.pgl.reservations.passenger;

import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pl.pgl.reservations.common.ConflictException;
import pl.pgl.reservations.common.NotFoundException;
import pl.pgl.reservations.common.StaleVersionException;
import pl.pgl.reservations.reservation.ReservationRepository;

@Service
@Transactional(readOnly = true)
public class PassengerService {

    private final PassengerRepository passengers;
    private final ReservationRepository reservations;

    public PassengerService(PassengerRepository passengers, ReservationRepository reservations) {
        this.passengers = passengers;
        this.reservations = reservations;
    }

    public List<PassengerResponse> findAll() {
        return passengers.findAllByOrderByLastNameAscFirstNameAsc().stream()
                .map(PassengerResponse::from)
                .toList();
    }

    public PassengerResponse findById(Long id) {
        return PassengerResponse.from(getPassenger(id));
    }

    @Transactional
    public PassengerResponse create(PassengerRequest request) {
        String email = normalizeEmail(request.email());
        if (passengers.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("Pasażer z adresem " + email + " już istnieje");
        }
        Passenger passenger = new Passenger(request.firstName().trim(), request.lastName().trim(),
                email, request.phone().trim());
        return PassengerResponse.from(passengers.save(passenger));
    }

    @Transactional
    public PassengerResponse update(Long id, PassengerRequest request) {
        Passenger passenger = getPassenger(id);
        StaleVersionException.check(passenger.getVersion(), request.version(), "Dane pasażera " + passenger.getFullName()
                + " zostały w międzyczasie zmienione przez kogoś innego. Odśwież dane i spróbuj ponownie.");
        String email = normalizeEmail(request.email());
        if (passengers.existsByEmailIgnoreCaseAndIdNot(email, id)) {
            throw new ConflictException("Pasażer z adresem " + email + " już istnieje");
        }
        passenger.setFirstName(request.firstName().trim());
        passenger.setLastName(request.lastName().trim());
        passenger.setEmail(email);
        passenger.setPhone(request.phone().trim());
        passengers.flush();
        return PassengerResponse.from(passenger);
    }

    @Transactional
    public void delete(Long id) {
        Passenger passenger = getPassenger(id);
        long count = reservations.countByPassengerId(id);
        if (count > 0) {
            throw new ConflictException("Nie można usunąć pasażera " + passenger.getFullName()
                    + " - ma " + count + " rezerwacj(e). Najpierw anuluj rezerwacje.");
        }
        passengers.delete(passenger);
    }

    private Passenger getPassenger(Long id) {
        return passengers.findById(id).orElseThrow(() -> NotFoundException.of("Pasażer", id));
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
