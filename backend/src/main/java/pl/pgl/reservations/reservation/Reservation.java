package pl.pgl.reservations.reservation;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

import pl.pgl.reservations.flight.Flight;
import pl.pgl.reservations.passenger.Passenger;

/**
 * Rezerwacja miejsca w locie. Dane pasażera i numer lotu nie są kopiowane do tej tabeli -
 * rezerwacja wskazuje na lot i pasażera, a API zwraca je razem (ReservationResponse).
 * Para (lot, miejsce) jest unikalna również na poziomie bazy danych.
 */
@Entity
@Table(name = "reservations",
        uniqueConstraints = @UniqueConstraint(name = "uk_reservations_flight_seat",
                columnNames = {"flight_id", "seat_number"}))
public class Reservation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Blokowanie optymistyczne: zapis z nieaktualną wersją jest odrzucany (HTTP 409). */
    @Version
    private Long version;

    @Column(name = "reservation_number", nullable = false, unique = true, length = 20)
    private String reservationNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "flight_id", nullable = false)
    private Flight flight;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "passenger_id", nullable = false)
    private Passenger passenger;

    @Column(name = "seat_number", nullable = false)
    private int seatNumber;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    protected Reservation() {
        // dla JPA
    }

    public Reservation(String reservationNumber, Flight flight, Passenger passenger, int seatNumber,
                       LocalDateTime createdAt) {
        this.reservationNumber = reservationNumber;
        this.flight = flight;
        this.passenger = passenger;
        this.seatNumber = seatNumber;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public Long getVersion() {
        return version;
    }

    public String getReservationNumber() {
        return reservationNumber;
    }

    public Flight getFlight() {
        return flight;
    }

    public void setFlight(Flight flight) {
        this.flight = flight;
    }

    public Passenger getPassenger() {
        return passenger;
    }

    public void setPassenger(Passenger passenger) {
        this.passenger = passenger;
    }

    public int getSeatNumber() {
        return seatNumber;
    }

    public void setSeatNumber(int seatNumber) {
        this.seatNumber = seatNumber;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
