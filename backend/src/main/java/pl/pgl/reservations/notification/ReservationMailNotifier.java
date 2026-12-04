package pl.pgl.reservations.notification;

import java.time.format.DateTimeFormatter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Wysyła pasażerowi potwierdzenie rezerwacji (numer rezerwacji, numer lotu, data wylotu).
 * <ul>
 *   <li>uruchamiane dopiero po zatwierdzeniu transakcji - mail nie wyjdzie dla rezerwacji, która się wycofała,</li>
 *   <li>asynchronicznie - wolny lub niedostępny serwer SMTP nie blokuje odpowiedzi API,</li>
 *   <li>błąd wysyłki jest logowany, ale nie anuluje rezerwacji.</li>
 * </ul>
 */
@Component
public class ReservationMailNotifier {

    private static final Logger log = LoggerFactory.getLogger(ReservationMailNotifier.class);
    static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private final JavaMailSender mailSender;
    private final String from;

    public ReservationMailNotifier(JavaMailSender mailSender, @Value("${app.mail.from}") String from) {
        this.mailSender = mailSender;
        this.from = from;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onReservationCreated(ReservationCreatedEvent event) {
        SimpleMailMessage message = buildMessage(event);
        try {
            mailSender.send(message);
            log.info("Wysłano potwierdzenie rezerwacji {} na adres {}", event.reservationNumber(), event.passengerEmail());
        } catch (MailException ex) {
            log.warn("Nie udało się wysłać maila dla rezerwacji {}: {}", event.reservationNumber(), ex.getMessage());
        }
    }

    SimpleMailMessage buildMessage(ReservationCreatedEvent event) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(event.passengerEmail());
        message.setSubject("Potwierdzenie rezerwacji " + event.reservationNumber()
                + " - lot " + event.flightNumber());
        message.setText("""
                Dzień dobry %s,

                dziękujemy za dokonanie rezerwacji. Szczegóły:

                  Numer rezerwacji: %s
                  Numer lotu:       %s
                  Trasa:            %s -> %s
                  Data wylotu:      %s
                  Miejsce:          %d

                Życzymy udanej podróży!
                Polska Grupa Lotnicza
                """.formatted(
                event.passengerFullName(),
                event.reservationNumber(),
                event.flightNumber(),
                event.origin(),
                event.destination(),
                DATE_FORMAT.format(event.departureTime()),
                event.seatNumber()));
        return message;
    }
}
