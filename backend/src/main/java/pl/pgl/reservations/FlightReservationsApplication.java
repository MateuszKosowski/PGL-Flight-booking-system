package pl.pgl.reservations;

import java.time.Clock;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableAsync
public class FlightReservationsApplication {

    public static void main(String[] args) {
        SpringApplication.run(FlightReservationsApplication.class, args);
    }

    /** Zegar jako bean - dzięki temu logikę "czy wylot już się odbył" da się testować. */
    @Bean
    Clock clock() {
        return Clock.systemDefaultZone();
    }
}
