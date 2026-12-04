package pl.pgl.reservations.flight;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.mockito.ArgumentMatchers.eq;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import pl.pgl.reservations.common.ConflictException;
import pl.pgl.reservations.common.NotFoundException;

@WebMvcTest(FlightController.class)
class FlightControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private FlightService service;

    @Test
    void returnsBadRequestWithFieldErrorsForInvalidFlight() throws Exception {
        String body = """
                {"flightNumber": "X", "origin": "", "destination": "Londyn",
                 "departureTime": "2099-12-24T07:15", "durationMinutes": 0,
                 "tripType": "ONE_WAY", "totalSeats": 5000}
                """;

        mvc.perform(post("/api/flights").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Błąd walidacji"))
                .andExpect(jsonPath("$.errors.flightNumber").exists())
                .andExpect(jsonPath("$.errors.origin").exists())
                .andExpect(jsonPath("$.errors.durationMinutes").exists())
                .andExpect(jsonPath("$.errors.totalSeats").exists());
        verifyNoInteractions(service);
    }

    @Test
    void emptyFieldsReportRequiredMessageEvenWhenOtherRulesAlsoFail() throws Exception {
        String body = """
                {"flightNumber": "", "origin": "", "destination": "", "departureTime": null,
                 "durationMinutes": null, "tripType": null, "totalSeats": null}
                """;

        mvc.perform(post("/api/flights").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.flightNumber").value("Numer lotu jest wymagany"))
                .andExpect(jsonPath("$.errors.origin").value("Miejsce wylotu jest wymagane"))
                .andExpect(jsonPath("$.errors.destination").value("Miejsce przylotu jest wymagane"))
                .andExpect(jsonPath("$.errors.departureTime").value("Data i godzina wylotu są wymagane"))
                .andExpect(jsonPath("$.errors.totalSeats").value("Liczba miejsc jest wymagana"));
    }

    @Test
    void returnsBadRequestForUnknownTripType() throws Exception {
        String body = """
                {"flightNumber": "LO1", "origin": "Warszawa", "destination": "Londyn",
                 "departureTime": "2099-12-24T07:15", "durationMinutes": 100,
                 "tripType": "THERE_AND_BACK_AGAIN", "totalSeats": 50}
                """;

        mvc.perform(post("/api/flights").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    void createsFlightAndReturnsLocation() throws Exception {
        given(service.create(any())).willReturn(new FlightResponse(3L, "LO1", "Warszawa", "Londyn",
                LocalDateTime.of(2099, 12, 24, 7, 15), 100, TripType.ONE_WAY, 50, List.of(), 50, false, 0L));
        String body = """
                {"flightNumber": "LO1", "origin": "Warszawa", "destination": "Londyn",
                 "departureTime": "2099-12-24T07:15", "durationMinutes": 100,
                 "tripType": "ONE_WAY", "totalSeats": 50}
                """;

        mvc.perform(post("/api/flights").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/flights/3"))
                .andExpect(jsonPath("$.flightNumber").value("LO1"))
                .andExpect(jsonPath("$.departureTime").value("2099-12-24T07:15:00"));
    }

    @Test
    void returnsNotFoundForUnknownFlight() throws Exception {
        given(service.findById(99L)).willThrow(NotFoundException.of("Lot", 99L));

        mvc.perform(get("/api/flights/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Lot o id 99 nie istnieje"));
    }

    @Test
    void returnsConflictFromService() throws Exception {
        given(service.create(any())).willThrow(new ConflictException("Lot o numerze LO1 już istnieje"));
        String body = """
                {"flightNumber": "LO1", "origin": "Warszawa", "destination": "Londyn",
                 "departureTime": "2099-12-24T07:15", "durationMinutes": 100,
                 "tripType": "ONE_WAY", "totalSeats": 50}
                """;

        mvc.perform(post("/api/flights").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Lot o numerze LO1 już istnieje"));
    }

    @Test
    void returnsBadRequestForNonNumericId() throws Exception {
        mvc.perform(get("/api/flights/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Nieprawidłowa wartość parametru 'id'"));
    }

    @Test
    void rejectsDepartureInThePastAndIllegalCharacters() throws Exception {
        String body = """
                {"flightNumber": "LO1", "origin": "War\\nszawa", "destination": "Londyn",
                 "departureTime": "2020-01-01T10:00", "durationMinutes": 100,
                 "tripType": "ONE_WAY", "totalSeats": 50}
                """;

        mvc.perform(post("/api/flights").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.departureTime").value("Data wylotu musi być w przyszłości"))
                .andExpect(jsonPath("$.errors.origin").exists());
    }

    @Test
    void acceptsTripTypeCaseInsensitively() throws Exception {
        given(service.create(any())).willReturn(new FlightResponse(3L, "LO1", "Warszawa", "Londyn",
                LocalDateTime.of(2099, 12, 24, 7, 15), 100, TripType.ROUND_TRIP, 50, List.of(), 50, false, 0L));
        String body = """
                {"flightNumber": "LO1", "origin": "Warszawa", "destination": "Londyn",
                 "departureTime": "2099-12-24T07:15", "durationMinutes": 100,
                 "tripType": "round_trip", "totalSeats": 50}
                """;

        mvc.perform(post("/api/flights").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());
    }

    @Test
    void mapsJpaOptimisticLockFailureToConflictWithStaleVersionCode() throws Exception {
        given(service.update(eq(1L), any())).willThrow(new ObjectOptimisticLockingFailureException(Flight.class, 1L));
        String body = """
                {"flightNumber": "LO1", "origin": "Warszawa", "destination": "Londyn",
                 "departureTime": "2099-12-24T07:15", "durationMinutes": 100,
                 "tripType": "ONE_WAY", "totalSeats": 50, "version": 0}
                """;

        mvc.perform(put("/api/flights/1").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STALE_VERSION"))
                .andExpect(jsonPath("$.title").value("Nieaktualne dane"));
    }

    @Test
    void returnsUnsupportedMediaTypeForNonJsonBody() throws Exception {
        mvc.perform(post("/api/flights").contentType(MediaType.TEXT_PLAIN).content("LO1"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.title").value("Nieobsługiwany format"));
    }

    @Test
    void returnsMethodNotAllowedForUnsupportedMethod() throws Exception {
        mvc.perform(patch("/api/flights/1").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isMethodNotAllowed());
    }

    @Test
    void returnsBadRequestForMalformedJson() throws Exception {
        mvc.perform(post("/api/flights").contentType(MediaType.APPLICATION_JSON).content("{\"flightNumber\": "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Nieprawidłowe dane"));
    }
}
