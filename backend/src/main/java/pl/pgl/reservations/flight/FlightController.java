package pl.pgl.reservations.flight;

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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/flights")
@Tag(name = "Loty")
public class FlightController {

    private final FlightService service;

    public FlightController(FlightService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "Lista lotów (posortowana po dacie wylotu)")
    public List<FlightResponse> findAll() {
        return service.findAll();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Szczegóły lotu wraz z zajętymi miejscami")
    public FlightResponse findById(@PathVariable Long id) {
        return service.findById(id);
    }

    @PostMapping
    @Operation(summary = "Dodanie lotu")
    public ResponseEntity<FlightResponse> create(@Valid @RequestBody FlightRequest request) {
        FlightResponse created = service.create(request);
        return ResponseEntity.created(URI.create("/api/flights/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modyfikacja lotu")
    public FlightResponse update(@PathVariable Long id, @Valid @RequestBody FlightRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Usunięcie lotu (tylko gdy nie ma rezerwacji)")
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }
}
