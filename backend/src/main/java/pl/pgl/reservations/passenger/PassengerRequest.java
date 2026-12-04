package pl.pgl.reservations.passenger;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import io.swagger.v3.oas.annotations.media.Schema;

/** Dane do utworzenia / modyfikacji pasażera. */
public record PassengerRequest(
        @NotBlank(message = "Imię jest wymagane")
        @Size(max = 50, message = "Imię może mieć maks. 50 znaków")
        @Pattern(regexp = NAME_PATTERN, message = "Imię może zawierać tylko litery, spacje, myślniki i apostrofy")
        String firstName,

        @NotBlank(message = "Nazwisko jest wymagane")
        @Size(max = 50, message = "Nazwisko może mieć maks. 50 znaków")
        @Pattern(regexp = NAME_PATTERN, message = "Nazwisko może zawierać tylko litery, spacje, myślniki i apostrofy")
        String lastName,

        @NotBlank(message = "Adres email jest wymagany")
        @Email(regexp = "^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$", message = "Niepoprawny adres email")
        @Size(max = 120, message = "Adres email może mieć maks. 120 znaków")
        String email,

        @NotBlank(message = "Numer telefonu jest wymagany")
        @Pattern(regexp = "^\\+?[0-9][0-9 -]{6,18}$",
                message = "Numer telefonu może zawierać cyfry, spacje, myślniki i opcjonalny '+' na początku (7-20 znaków)")
        String phone,

        @Schema(description = "Wersja rekordu z ostatniego odczytu - wymagana przy modyfikacji (PUT), ignorowana przy tworzeniu")
        Long version
) {

    /** Np. "Anna", "Anna Maria", "Żółć-Ąbecka", "O'Brien" - człony z liter rozdzielone spacją, myślnikiem lub apostrofem. */
    static final String NAME_PATTERN = "^\\s*\\p{L}+(?:[ '’-]\\p{L}+)*\\s*$";
}
