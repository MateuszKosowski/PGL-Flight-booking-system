package pl.pgl.reservations.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

@ExtendWith(MockitoExtension.class)
class ReservationMailNotifierTest {

    private static final ReservationCreatedEvent EVENT = new ReservationCreatedEvent(
            "PGL-ABC234", "LO281", "Warszawa", "Londyn",
            LocalDateTime.of(2026, 12, 24, 7, 15), 12, "Anna Nowak", "anna@example.com");

    @Mock
    private JavaMailSender mailSender;

    @Test
    void sendsConfirmationWithReservationNumberFlightNumberAndDepartureDate() {
        ReservationMailNotifier notifier = new ReservationMailNotifier(mailSender, "rezerwacje@pgl.local");

        notifier.onReservationCreated(EVENT);

        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(captor.capture());
        SimpleMailMessage message = captor.getValue();
        assertThat(message.getTo()).containsExactly("anna@example.com");
        assertThat(message.getFrom()).isEqualTo("rezerwacje@pgl.local");
        assertThat(message.getSubject()).contains("PGL-ABC234");
        assertThat(message.getText())
                .contains("PGL-ABC234")
                .contains("LO281")
                .contains("24.12.2026 07:15")
                .contains("Anna Nowak");
    }

    @Test
    void mailFailureDoesNotPropagate() {
        ReservationMailNotifier notifier = new ReservationMailNotifier(mailSender, "rezerwacje@pgl.local");
        willThrow(new MailSendException("SMTP niedostępny")).given(mailSender).send(any(SimpleMailMessage.class));

        assertThatCode(() -> notifier.onReservationCreated(EVENT)).doesNotThrowAnyException();
    }
}
