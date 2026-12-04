package pl.pgl.reservations.common;

/** Operacja sprzeczna z aktualnym stanem danych (np. zajęte miejsce) - mapowana na HTTP 409. */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
