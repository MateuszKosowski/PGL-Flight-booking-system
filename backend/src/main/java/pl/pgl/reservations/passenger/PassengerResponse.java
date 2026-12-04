package pl.pgl.reservations.passenger;

public record PassengerResponse(
        Long id,
        String firstName,
        String lastName,
        String email,
        String phone,
        Long version
) {

    static PassengerResponse from(Passenger passenger) {
        return new PassengerResponse(passenger.getId(), passenger.getFirstName(), passenger.getLastName(),
                passenger.getEmail(), passenger.getPhone(), passenger.getVersion());
    }
}
