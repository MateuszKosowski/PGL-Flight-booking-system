package pl.pgl.reservations.reservation;

import java.security.SecureRandom;

import org.springframework.stereotype.Component;

/** Generuje czytelne numery rezerwacji w formacie PGL-XXXXXX (bez mylących znaków 0/O, 1/I). */
@Component
public class ReservationNumberGenerator {

    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int LENGTH = 6;

    private final SecureRandom random = new SecureRandom();

    public String generate() {
        StringBuilder sb = new StringBuilder("PGL-");
        for (int i = 0; i < LENGTH; i++) {
            sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }
}
