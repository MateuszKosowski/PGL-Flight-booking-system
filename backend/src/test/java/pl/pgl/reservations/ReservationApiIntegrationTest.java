package pl.pgl.reservations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Test całego przepływu przez HTTP: kontrolery -> serwisy -> JPA -> H2 (z migracjami Flyway)
 * oraz asynchroniczna wysyłka maila po zatwierdzeniu transakcji.
 */
@SpringBootTest(properties = "app.demo-data.enabled=false")
@AutoConfigureMockMvc
class ReservationApiIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @MockitoBean
    private JavaMailSender mailSender;

    @Test
    void fullReservationLifecycle() throws Exception {
        LocalDateTime departure = LocalDateTime.now().plusDays(7).truncatedTo(ChronoUnit.MINUTES);
        long flightId = createFlight("LO900", departure, 12);
        long annaId = createPassenger("Anna", "Nowak", "anna.it@example.com");
        long janId = createPassenger("Jan", "Kowalski", "jan.it@example.com");

        // utworzenie rezerwacji
        JsonNode reservation = body(postJson("/api/reservations",
                "{\"flightId\": %d, \"passengerId\": %d, \"seatNumber\": 3}".formatted(flightId, annaId))
                .andExpect(status().isCreated()));
        long reservationId = reservation.get("id").asLong();
        String reservationNumber = reservation.get("reservationNumber").asText();
        assertThat(reservationNumber).matches("PGL-[A-Z0-9]{6}");
        assertThat(reservation.get("flightNumber").asText()).isEqualTo("LO900");
        assertThat(reservation.get("passengerFullName").asText()).isEqualTo("Anna Nowak");
        assertThat(reservation.get("passengerEmail").asText()).isEqualTo("anna.it@example.com");
        assertThat(reservation.get("departed").asBoolean()).isFalse();

        // mail do pasażera
        ArgumentCaptor<SimpleMailMessage> mail = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, timeout(5000)).send(mail.capture());
        assertThat(mail.getValue().getTo()).containsExactly("anna.it@example.com");
        assertThat(mail.getValue().getText())
                .contains(reservationNumber)
                .contains("LO900")
                .contains(departure.format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")));

        // to samo miejsce dla innego pasażera -> 409
        postJson("/api/reservations",
                "{\"flightId\": %d, \"passengerId\": %d, \"seatNumber\": 3}".formatted(flightId, janId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Miejsce nr 3 w locie LO900 jest już zarezerwowane"));

        // miejsce spoza samolotu -> 400
        postJson("/api/reservations",
                "{\"flightId\": %d, \"passengerId\": %d, \"seatNumber\": 13}".formatted(flightId, janId))
                .andExpect(status().isBadRequest());

        // lot pokazuje zajęte miejsca
        mvc.perform(get("/api/flights/" + flightId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reservedSeats[0]").value(3))
                .andExpect(jsonPath("$.availableSeats").value(11));

        // zmiana miejsca w rezerwacji
        mvc.perform(put("/api/reservations/" + reservationId).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"flightId\": %d, \"passengerId\": %d, \"seatNumber\": 5, \"version\": %d}"
                                .formatted(flightId, annaId, reservation.get("version").asLong())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.seatNumber").value(5))
                .andExpect(jsonPath("$.version").value(reservation.get("version").asLong() + 1));

        // wyszukanie po numerze rezerwacji
        mvc.perform(get("/api/reservations/number/" + reservationNumber.toLowerCase()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(reservationId));

        // nie da się usunąć lotu ani pasażera z rezerwacją
        mvc.perform(delete("/api/flights/" + flightId)).andExpect(status().isConflict());
        mvc.perform(delete("/api/passengers/" + annaId)).andExpect(status().isConflict());

        // anulowanie rezerwacji, potem usunięcie lotu
        mvc.perform(delete("/api/reservations/" + reservationId)).andExpect(status().isNoContent());
        mvc.perform(get("/api/reservations/" + reservationId)).andExpect(status().isNotFound());
        mvc.perform(delete("/api/flights/" + flightId)).andExpect(status().isNoContent());
        mvc.perform(delete("/api/passengers/" + annaId)).andExpect(status().isNoContent());
    }

    /**
     * 10 pasażerów jednocześnie próbuje zarezerwować to samo miejsce. Dokładnie jedna rezerwacja
     * ma się udać, pozostałe mają dostać 409 (a nie 500) i w bazie ma zostać jedna rezerwacja.
     */
    @Test
    void concurrentBookingsOfSameSeatAllowExactlyOne() throws Exception {
        long flightId = createFlight("LO901", LocalDateTime.now().plusDays(3).truncatedTo(ChronoUnit.MINUTES), 10);
        int attempts = 10;
        List<Long> passengerIds = new ArrayList<>();
        for (int i = 0; i < attempts; i++) {
            passengerIds.add(createPassenger("Jan", "Rownolegly", "race" + i + "@example.com"));
        }

        ExecutorService pool = Executors.newFixedThreadPool(attempts);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Integer>> results = new ArrayList<>();
            for (Long passengerId : passengerIds) {
                results.add(pool.submit(() -> {
                    start.await();
                    return postJson("/api/reservations",
                            "{\"flightId\": %d, \"passengerId\": %d, \"seatNumber\": 7}".formatted(flightId, passengerId))
                            .andReturn().getResponse().getStatus();
                }));
            }
            start.countDown();

            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> result : results) {
                statuses.add(result.get(30, TimeUnit.SECONDS));
            }
            assertThat(statuses).containsOnly(201, 409);
            assertThat(statuses).filteredOn(s -> s == 201).hasSize(1);
        } finally {
            pool.shutdownNow();
        }

        mvc.perform(get("/api/reservations").param("flightId", String.valueOf(flightId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    /**
     * Dwie osoby otwierają do edycji tego samego pasażera. Pierwsza zapisuje zmiany, druga próbuje zapisać
     * swoje na podstawie starej wersji - dostaje 409 STALE_VERSION, a zmiany pierwszej osoby zostają.
     */
    @Test
    void secondEditorWithStaleVersionGetsConflictInsteadOfOverwriting() throws Exception {
        long id = createPassenger("Karol", "Pierwszy", "karol.it@example.com");
        long versionSeenByBoth = body(mvc.perform(get("/api/passengers/" + id))).get("version").asLong();

        mvc.perform(put("/api/passengers/" + id).contentType(MediaType.APPLICATION_JSON).content("""
                        {"firstName": "Karol", "lastName": "Zmieniony", "email": "karol.it@example.com",
                         "phone": "+48 600 100 200", "version": %d}
                        """.formatted(versionSeenByBoth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(versionSeenByBoth + 1));

        mvc.perform(put("/api/passengers/" + id).contentType(MediaType.APPLICATION_JSON).content("""
                        {"firstName": "Karol", "lastName": "Nadpisany", "email": "karol.it@example.com",
                         "phone": "+48 999 999 999", "version": %d}
                        """.formatted(versionSeenByBoth)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STALE_VERSION"));

        mvc.perform(get("/api/passengers/" + id))
                .andExpect(jsonPath("$.lastName").value("Zmieniony"))
                .andExpect(jsonPath("$.phone").value("+48 600 100 200"));

        // PUT bez wersji -> 400
        mvc.perform(put("/api/passengers/" + id).contentType(MediaType.APPLICATION_JSON).content("""
                        {"firstName": "Karol", "lastName": "Bezwersji", "email": "karol.it@example.com", "phone": "+48 600 100 200"}
                        """))
                .andExpect(status().isBadRequest());
    }

    /**
     * 10 równoczesnych edycji lotu z tą samą, aktualną wersją: wszystkie przechodzą sprawdzenie w serwisie,
     * ale tylko jedna może wygrać na poziomie bazy (UPDATE ... WHERE version = ?). Reszta dostaje 409.
     */
    @Test
    void concurrentUpdatesWithSameVersionAllowExactlyOne() throws Exception {
        LocalDateTime departure = LocalDateTime.now().plusDays(5).truncatedTo(ChronoUnit.MINUTES);
        long flightId = createFlight("LO903", departure, 10);
        long version = body(mvc.perform(get("/api/flights/" + flightId))).get("version").asLong();

        int attempts = 10;
        ExecutorService pool = Executors.newFixedThreadPool(attempts);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Integer>> results = new ArrayList<>();
            for (int i = 0; i < attempts; i++) {
                int seats = 20 + i;
                results.add(pool.submit(() -> {
                    start.await();
                    return mvc.perform(put("/api/flights/" + flightId).contentType(MediaType.APPLICATION_JSON).content("""
                                    {"flightNumber": "LO903", "origin": "Warszawa", "destination": "Rzym",
                                     "departureTime": "%s", "durationMinutes": 150, "tripType": "ROUND_TRIP",
                                     "totalSeats": %d, "version": %d}
                                    """.formatted(departure, seats, version)))
                            .andReturn().getResponse().getStatus();
                }));
            }
            start.countDown();

            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> result : results) {
                statuses.add(result.get(30, TimeUnit.SECONDS));
            }
            assertThat(statuses).containsOnly(200, 409);
            assertThat(statuses).filteredOn(s -> s == 200).hasSize(1);
        } finally {
            pool.shutdownNow();
        }

        mvc.perform(get("/api/flights/" + flightId)).andExpect(jsonPath("$.version").value(version + 1));
    }

    @Test
    void rejectsFractionalSeatNumberInsteadOfTruncatingIt() throws Exception {
        long flightId = createFlight("LO902", LocalDateTime.now().plusDays(3).truncatedTo(ChronoUnit.MINUTES), 10);
        long passengerId = createPassenger("Ola", "Ułamkowa", "ola.it@example.com");

        postJson("/api/reservations",
                "{\"flightId\": %d, \"passengerId\": %d, \"seatNumber\": 2.5}".formatted(flightId, passengerId))
                .andExpect(status().isBadRequest());
    }

    @Test
    void acceptsPolishAndCompoundNamesButRejectsDigits() throws Exception {
        postJson("/api/passengers", """
                {"firstName": "Łucja", "lastName": "Żółć-Ąbecka", "email": "lucja.it@example.com", "phone": "+48 600 100 200"}
                """).andExpect(status().isCreated());
        postJson("/api/passengers", """
                {"firstName": "Sean", "lastName": "O'Brien", "email": "sean.it@example.com", "phone": "+353 1 234 5678"}
                """).andExpect(status().isCreated());
        postJson("/api/passengers", """
                {"firstName": "R2D2", "lastName": "Robot", "email": "r2.it@example.com", "phone": "+48 600 100 200"}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.firstName").exists());
    }

    @Test
    void validatesPassengerInput() throws Exception {
        postJson("/api/passengers", """
                {"firstName": "", "lastName": "Nowak", "email": "to-nie-jest-email", "phone": "abc"}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.firstName").exists())
                .andExpect(jsonPath("$.errors.email").value("Niepoprawny adres email"))
                .andExpect(jsonPath("$.errors.phone").exists());
    }

    @Test
    void rejectsDuplicatePassengerEmail() throws Exception {
        createPassenger("Ewa", "Zielińska", "ewa.it@example.com");

        postJson("/api/passengers", """
                {"firstName": "Ewa", "lastName": "Inna", "email": "EWA.it@example.com", "phone": "+48 600 000 000"}
                """)
                .andExpect(status().isConflict());
    }

    private long createFlight(String number, LocalDateTime departure, int seats) throws Exception {
        String request = """
                {"flightNumber": "%s", "origin": "Warszawa", "destination": "Rzym",
                 "departureTime": "%s", "durationMinutes": 150, "tripType": "ROUND_TRIP", "totalSeats": %d}
                """.formatted(number, departure, seats);
        return body(postJson("/api/flights", request).andExpect(status().isCreated())).get("id").asLong();
    }

    private long createPassenger(String firstName, String lastName, String email) throws Exception {
        String request = """
                {"firstName": "%s", "lastName": "%s", "email": "%s", "phone": "+48 600 100 200"}
                """.formatted(firstName, lastName, email);
        return body(postJson("/api/passengers", request).andExpect(status().isCreated())).get("id").asLong();
    }

    private ResultActions postJson(String url, String content) throws Exception {
        return mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(content));
    }

    private JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }
}
