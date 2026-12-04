package pl.pgl.reservations.common;

/**
 * Klient próbuje zapisać zmiany na podstawie nieaktualnych danych - ktoś inny zmienił rekord
 * po jego odczycie. Mapowane na HTTP 409 z właściwością {@code code = "STALE_VERSION"}.
 */
public class StaleVersionException extends ConflictException {

    public static final String CODE = "STALE_VERSION";

    public StaleVersionException(String message) {
        super(message);
    }

    /**
     * Porównuje wersję z żądania z aktualną wersją rekordu.
     *
     * @param current         aktualna wersja w bazie
     * @param expected        wersja, którą klient odczytał (pole "version" w żądaniu PUT)
     * @param conflictMessage komunikat, gdy wersje się różnią
     */
    public static void check(Long current, Long expected, String conflictMessage) {
        if (expected == null) {
            throw new BadRequestException(
                    "Pole 'version' jest wymagane przy modyfikacji - przekaż wartość z ostatniego odczytu rekordu");
        }
        if (!expected.equals(current)) {
            throw new StaleVersionException(conflictMessage);
        }
    }
}
