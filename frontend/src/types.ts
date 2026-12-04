export type TripType = 'ONE_WAY' | 'ROUND_TRIP';

export interface Flight {
  id: number;
  flightNumber: string;
  origin: string;
  destination: string;
  departureTime: string;
  durationMinutes: number;
  tripType: TripType;
  totalSeats: number;
  reservedSeats: number[];
  availableSeats: number;
  departed: boolean;
  version: number;
}

export interface FlightInput {
  flightNumber: string;
  origin: string;
  destination: string;
  departureTime: string | null;
  durationMinutes: number | null;
  tripType: TripType;
  totalSeats: number | null;
  /** wersja z ostatniego odczytu - wymagana przy modyfikacji */
  version?: number | null;
}

export interface Passenger {
  id: number;
  firstName: string;
  lastName: string;
  email: string;
  phone: string;
  version: number;
}

export type PassengerInput = Omit<Passenger, 'id' | 'version'> & { version?: number | null };

export interface Reservation {
  id: number;
  reservationNumber: string;
  flightId: number;
  flightNumber: string;
  origin: string;
  destination: string;
  departureTime: string;
  seatNumber: number;
  passengerId: number;
  passengerFullName: string;
  passengerEmail: string;
  passengerPhone: string;
  departed: boolean;
  createdAt: string;
  version: number;
}

export interface ReservationInput {
  flightId: number;
  passengerId: number;
  seatNumber: number;
  version?: number | null;
}
