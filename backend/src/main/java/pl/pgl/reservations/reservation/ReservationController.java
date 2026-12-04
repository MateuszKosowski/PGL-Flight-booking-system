package pl.pgl.reservations.reservation;

import java.net.URI;
import java.util.List;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/reservations")
@Tag(name = "Rezerwacje")
public class ReservationController {

    private final ReservationService service;

    public ReservationController(ReservationService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "Lista rezerwacji (opcjonalnie filtrowana po locie lub pasażerze)")
    public List<ReservationResponse> findAll(@RequestParam(required = false) Long flightId,
                                             @RequestParam(required = false) Long passengerId) {
        return service.findAll(flightId, passengerId);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Szczegóły rezerwacji")
    public ReservationResponse findById(@PathVariable Long id) {
        return service.findById(id);
    }

    @GetMapping("/number/{reservationNumber}")
    @Operation(summary = "Wyszukanie rezerwacji po numerze (np. PGL-AB12CD)")
    public ReservationResponse findByNumber(@PathVariable String reservationNumber) {
        return service.findByNumber(reservationNumber);
    }

    @PostMapping
    @Operation(summary = "Utworzenie rezerwacji - sprawdza dostępność miejsca i wysyła mail do pasażera")
    public ResponseEntity<ReservationResponse> create(@Valid @RequestBody ReservationRequest request) {
        ReservationResponse created = service.create(request);
        return ResponseEntity.created(URI.create("/api/reservations/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modyfikacja rezerwacji (zmiana lotu, pasażera lub miejsca)")
    public ReservationResponse update(@PathVariable Long id, @Valid @RequestBody ReservationRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Anulowanie (usunięcie) rezerwacji")
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }
}
