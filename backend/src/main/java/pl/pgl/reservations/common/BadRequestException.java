package pl.pgl.reservations.common;

/** Dane wejściowe poprawne składniowo, ale niepoprawne biznesowo - mapowane na HTTP 400. */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
