package pl.pgl.reservations.reservation;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {

    @EntityGraph(attributePaths = {"flight", "passenger"})
    List<Reservation> findAllByOrderByCreatedAtDesc();

    @EntityGraph(attributePaths = {"flight", "passenger"})
    List<Reservation> findAllByFlightIdOrderBySeatNumberAsc(Long flightId);

    @EntityGraph(attributePaths = {"flight", "passenger"})
    List<Reservation> findAllByPassengerIdOrderByCreatedAtDesc(Long passengerId);

    @EntityGraph(attributePaths = {"flight", "passenger"})
    Optional<Reservation> findWithDetailsById(Long id);

    @EntityGraph(attributePaths = {"flight", "passenger"})
    Optional<Reservation> findByReservationNumber(String reservationNumber);

    boolean existsByReservationNumber(String reservationNumber);

    boolean existsByFlightIdAndSeatNumber(Long flightId, int seatNumber);

    boolean existsByFlightIdAndSeatNumberAndIdNot(Long flightId, int seatNumber, Long id);

    boolean existsByFlightIdAndPassengerId(Long flightId, Long passengerId);

    boolean existsByFlightIdAndPassengerIdAndIdNot(Long flightId, Long passengerId, Long id);

    long countByFlightId(Long flightId);

    long countByPassengerId(Long passengerId);

    @Query("select r.seatNumber from Reservation r where r.flight.id = :flightId")
    List<Integer> findSeatNumbersByFlightId(@Param("flightId") Long flightId);

    @Query("select max(r.seatNumber) from Reservation r where r.flight.id = :flightId")
    Integer findMaxSeatNumberByFlightId(@Param("flightId") Long flightId);

    @Query("select new pl.pgl.reservations.reservation.SeatAssignment(r.flight.id, r.seatNumber) from Reservation r")
    List<SeatAssignment> findAllSeatAssignments();
}
