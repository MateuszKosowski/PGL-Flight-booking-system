import { useEffect, useMemo, useState, type FormEvent } from 'react';
import { api, ApiError, isStaleVersion } from '../api';
import { formatDateTime } from '../format';
import type { Flight, Passenger, Reservation } from '../types';
import { EmptyRow, Field, StatusBadge, type Notify } from './common';

interface FormState {
  flightId: string;
  passengerId: string;
  seatNumber: number | null;
}

const emptyForm: FormState = { flightId: '', passengerId: '', seatNumber: null };

export function ReservationsPage({ notify }: { notify: Notify }) {
  const [reservations, setReservations] = useState<Reservation[]>([]);
  const [flights, setFlights] = useState<Flight[]>([]);
  const [passengers, setPassengers] = useState<Passenger[]>([]);
  const [form, setForm] = useState<FormState>(emptyForm);
  const [editing, setEditing] = useState<Reservation | null>(null);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [saving, setSaving] = useState(false);
  const [query, setQuery] = useState('');

  const load = () =>
    Promise.all([api.reservations.list(), api.flights.list(), api.passengers.list()])
      .then(([r, f, p]) => {
        setReservations(r);
        setFlights(f);
        setPassengers(p);
      })
      .catch((e: ApiError) => notify(e.message, 'error'));

  useEffect(() => {
    load();
  }, []);

  const selectedFlight = flights.find((f) => String(f.id) === form.flightId);
  const bookableFlights = flights.filter((f) => !f.departed);

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    if (!q) return reservations;
    return reservations.filter((r) =>
      [r.reservationNumber, r.flightNumber, r.passengerFullName, r.passengerEmail]
        .some((v) => v.toLowerCase().includes(q)),
    );
  }, [reservations, query]);

  const reset = () => {
    setForm(emptyForm);
    setEditing(null);
    setErrors({});
  };

  const edit = (r: Reservation) => {
    setEditing(r);
    setErrors({});
    setForm({ flightId: String(r.flightId), passengerId: String(r.passengerId), seatNumber: r.seatNumber });
  };

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    const clientErrors: Record<string, string> = {};
    if (!form.flightId) clientErrors.flightId = 'Wybierz lot';
    if (!form.passengerId) clientErrors.passengerId = 'Wybierz pasażera';
    if (form.seatNumber === null) clientErrors.seatNumber = 'Wybierz miejsce na planie';
    if (Object.keys(clientErrors).length) {
      setErrors(clientErrors);
      return;
    }
    const input = {
      flightId: Number(form.flightId),
      passengerId: Number(form.passengerId),
      seatNumber: form.seatNumber!,
    };
    setSaving(true);
    try {
      if (editing === null) {
        const created = await api.reservations.create(input);
        notify(
          `Utworzono rezerwację ${created.reservationNumber} – potwierdzenie wysłano na ${created.passengerEmail}`,
        );
      } else {
        const updated = await api.reservations.update(editing.id, { ...input, version: editing.version });
        notify(`Zapisano zmiany w rezerwacji ${updated.reservationNumber}`);
      }
      reset();
      await load();
    } catch (err) {
      if (isStaleVersion(err) && editing !== null) {
        notify('Ktoś w międzyczasie zmienił tę rezerwację. Wczytano aktualne dane – wprowadź swoje zmiany ponownie.', 'error');
        await load();
        await api.reservations.get(editing.id).then(edit).catch(reset);
        return;
      }
      const apiError = err as ApiError;
      setErrors(apiError.fieldErrors ?? {});
      notify(apiError.message, 'error');
      await load(); // np. ktoś w międzyczasie zajął miejsce - odśwież plan miejsc
    } finally {
      setSaving(false);
    }
  };

  const cancel = async (r: Reservation) => {
    if (!confirm(`Anulować rezerwację ${r.reservationNumber} (${r.passengerFullName})?`)) return;
    try {
      await api.reservations.remove(r.id);
      notify(`Anulowano rezerwację ${r.reservationNumber}`);
      if (editing?.id === r.id) reset();
      await load();
    } catch (err) {
      notify((err as ApiError).message, 'error');
    }
  };

  return (
    <div className="page">
      <form className="card form" onSubmit={submit} noValidate>
        <h2>{editing === null ? 'Nowa rezerwacja' : `Edycja rezerwacji ${editing.reservationNumber}`}</h2>
        <div className="form__grid">
          <Field label="Lot" error={errors.flightId}>
            <select
              value={form.flightId}
              onChange={(e) => setForm((f) => ({ ...f, flightId: e.target.value, seatNumber: null }))}
            >
              <option value="">— wybierz lot —</option>
              {bookableFlights.map((f) => (
                <option key={f.id} value={f.id}>
                  {f.flightNumber}: {f.origin} → {f.destination}, {formatDateTime(f.departureTime)} ({f.availableSeats} wolnych)
                </option>
              ))}
            </select>
          </Field>
          <Field label="Pasażer" error={errors.passengerId}>
            <select value={form.passengerId} onChange={(e) => setForm((f) => ({ ...f, passengerId: e.target.value }))}>
              <option value="">— wybierz pasażera —</option>
              {passengers.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.firstName} {p.lastName} ({p.email})
                </option>
              ))}
            </select>
          </Field>
        </div>

        <Field
          label={
            form.seatNumber === null ? 'Miejsce' : `Miejsce – wybrane: ${form.seatNumber}`
          }
          error={errors.seatNumber}
        >
          {selectedFlight ? (
            <SeatMap
              flight={selectedFlight}
              selected={form.seatNumber}
              ownSeat={editing && editing.flightId === selectedFlight.id ? editing.seatNumber : null}
              onSelect={(seat) => setForm((f) => ({ ...f, seatNumber: seat }))}
            />
          ) : (
            <div className="hint">Najpierw wybierz lot, aby zobaczyć plan miejsc.</div>
          )}
        </Field>

        <div className="form__actions">
          <button type="submit" className="btn btn--primary" disabled={saving}>
            {editing === null ? 'Zarezerwuj' : 'Zapisz zmiany'}
          </button>
          {editing !== null && (
            <button type="button" className="btn" onClick={reset}>
              Anuluj edycję
            </button>
          )}
        </div>
      </form>

      <div className="card">
        <div className="card__header">
          <h2>Rezerwacje ({reservations.length})</h2>
          <input
            className="search"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Szukaj: numer, lot, pasażer…"
          />
        </div>
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Nr rezerwacji</th>
                <th>Lot</th>
                <th>Wylot</th>
                <th>Miejsce</th>
                <th>Pasażer</th>
                <th>Email</th>
                <th>Telefon</th>
                <th>Status</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {filtered.length === 0 && <EmptyRow colSpan={9} text="Brak rezerwacji" />}
              {filtered.map((r) => (
                <tr key={r.id} className={editing?.id === r.id ? 'row--active' : undefined}>
                  <td className="mono strong">{r.reservationNumber}</td>
                  <td>
                    <span className="mono">{r.flightNumber}</span>
                    <div className="small muted">
                      {r.origin} → {r.destination}
                    </div>
                  </td>
                  <td>{formatDateTime(r.departureTime)}</td>
                  <td className="mono">{r.seatNumber}</td>
                  <td>{r.passengerFullName}</td>
                  <td>{r.passengerEmail}</td>
                  <td className="mono">{r.passengerPhone}</td>
                  <td>
                    <StatusBadge departed={r.departed} />
                  </td>
                  <td className="actions">
                    <button className="btn btn--small" onClick={() => edit(r)} disabled={r.departed}>
                      Edytuj
                    </button>
                    <button className="btn btn--small btn--danger" onClick={() => cancel(r)}>
                      Anuluj
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}

function SeatMap({
  flight,
  selected,
  ownSeat,
  onSelect,
}: {
  flight: Flight;
  selected: number | null;
  ownSeat: number | null;
  onSelect: (seat: number) => void;
}) {
  const reserved = new Set(flight.reservedSeats);
  const seats = Array.from({ length: flight.totalSeats }, (_, i) => i + 1);
  return (
    <div>
      <div className="seatmap">
        {seats.map((seat) => {
          const taken = reserved.has(seat) && seat !== ownSeat;
          const cls = ['seat', taken && 'seat--taken', seat === selected && 'seat--selected']
            .filter(Boolean)
            .join(' ');
          return (
            <button
              key={seat}
              type="button"
              className={cls}
              disabled={taken}
              title={taken ? `Miejsce ${seat} – zajęte` : `Miejsce ${seat}`}
              onClick={() => onSelect(seat)}
            >
              {seat}
            </button>
          );
        })}
      </div>
      <div className="legend">
        <span><i className="seat seat--legend" /> wolne</span>
        <span><i className="seat seat--legend seat--taken" /> zajęte</span>
        <span><i className="seat seat--legend seat--selected" /> wybrane</span>
      </div>
    </div>
  );
}
