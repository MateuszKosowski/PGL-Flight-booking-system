package pl.pgl.reservations.common;

/** Zasób nie istnieje - mapowany na HTTP 404. */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }

    public static NotFoundException of(String resource, Object id) {
        return new NotFoundException(resource + " o id " + id + " nie istnieje");
    }
}
