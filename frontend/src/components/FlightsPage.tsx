import { useEffect, useState, type FormEvent } from 'react';
import { api, ApiError, isStaleVersion } from '../api';
import { formatDateTime, formatDuration, toDateTimeInput, tripTypeLabel } from '../format';
import type { Flight, FlightInput, TripType } from '../types';
import { EmptyRow, Field, StatusBadge, type Notify } from './common';

interface FormState {
  flightNumber: string;
  origin: string;
  destination: string;
  departureTime: string;
  durationMinutes: string;
  tripType: TripType;
  totalSeats: string;
}

const emptyForm: FormState = {
  flightNumber: '',
  origin: '',
  destination: '',
  departureTime: '',
  durationMinutes: '',
  tripType: 'ONE_WAY',
  totalSeats: '',
};

export function FlightsPage({ notify }: { notify: Notify }) {
  const [flights, setFlights] = useState<Flight[]>([]);
  const [form, setForm] = useState<FormState>(emptyForm);
  const [editingId, setEditingId] = useState<number | null>(null);
  const [editingVersion, setEditingVersion] = useState<number | null>(null);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [saving, setSaving] = useState(false);

  const load = () =>
    api.flights
      .list()
      .then(setFlights)
      .catch((e: ApiError) => notify(e.message, 'error'));

  useEffect(() => {
    load();
  }, []);

  const set = (key: keyof FormState) => (e: { target: { value: string } }) =>
    setForm((f) => ({ ...f, [key]: e.target.value }));

  const reset = () => {
    setForm(emptyForm);
    setEditingId(null);
    setEditingVersion(null);
    setErrors({});
  };

  const edit = (flight: Flight) => {
    setEditingId(flight.id);
    setEditingVersion(flight.version);
    setErrors({});
    setForm({
      flightNumber: flight.flightNumber,
      origin: flight.origin,
      destination: flight.destination,
      departureTime: toDateTimeInput(flight.departureTime),
      durationMinutes: String(flight.durationMinutes),
      tripType: flight.tripType,
      totalSeats: String(flight.totalSeats),
    });
  };

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    // puste pola wysyłamy jako null, żeby backend zwrócił "pole wymagane", a nie "musi być >= 1"
    const toNumber = (v: string) => (v.trim() === '' ? null : Number(v));
    const input: FlightInput = {
      ...form,
      flightNumber: form.flightNumber.trim().toUpperCase(),
      departureTime: form.departureTime || null,
      durationMinutes: toNumber(form.durationMinutes),
      totalSeats: toNumber(form.totalSeats),
    };
    setSaving(true);
    try {
      if (editingId === null) {
        const created = await api.flights.create(input);
        notify(`Dodano lot ${created.flightNumber}`);
      } else {
        const updated = await api.flights.update(editingId, { ...input, version: editingVersion });
        notify(`Zapisano zmiany w locie ${updated.flightNumber}`);
      }
      reset();
      await load();
    } catch (err) {
      if (isStaleVersion(err) && editingId !== null) {
        // ktoś inny zapisał zmiany w tym locie - pokazujemy aktualne dane zamiast je nadpisywać
        notify('Ktoś w międzyczasie zmienił ten lot. Wczytano aktualne dane – wprowadź swoje zmiany ponownie.', 'error');
        await load();
        await api.flights.get(editingId).then(edit).catch(reset);
        return;
      }
      const apiError = err as ApiError;
      setErrors(apiError.fieldErrors ?? {});
      notify(apiError.message, 'error');
    } finally {
      setSaving(false);
    }
  };

  const remove = async (flight: Flight) => {
    if (!confirm(`Usunąć lot ${flight.flightNumber}?`)) return;
    try {
      await api.flights.remove(flight.id);
      notify(`Usunięto lot ${flight.flightNumber}`);
      if (editingId === flight.id) reset();
      await load();
    } catch (err) {
      notify((err as ApiError).message, 'error');
    }
  };

  return (
    <div className="page">
      <form className="card form" onSubmit={submit} noValidate>
        <h2>{editingId === null ? 'Nowy lot' : `Edycja lotu ${form.flightNumber}`}</h2>
        <div className="form__grid">
          <Field label="Numer lotu" error={errors.flightNumber}>
            <input value={form.flightNumber} onChange={set('flightNumber')} placeholder="LO281" maxLength={6} />
          </Field>
          <Field label="Rodzaj lotu" error={errors.tripType}>
            <select value={form.tripType} onChange={set('tripType')}>
              <option value="ONE_WAY">{tripTypeLabel.ONE_WAY}</option>
              <option value="ROUND_TRIP">{tripTypeLabel.ROUND_TRIP}</option>
            </select>
          </Field>
          <Field label="Miejsce wylotu" error={errors.origin}>
            <input value={form.origin} onChange={set('origin')} placeholder="Warszawa (WAW)" />
          </Field>
          <Field label="Miejsce przylotu" error={errors.destination}>
            <input value={form.destination} onChange={set('destination')} placeholder="Londyn (LHR)" />
          </Field>
          <Field label="Data i godzina wylotu" error={errors.departureTime}>
            <input
              type="datetime-local"
              value={form.departureTime}
              min={toDateTimeInput(new Date(Date.now() - new Date().getTimezoneOffset() * 60000).toISOString())}
              onChange={set('departureTime')}
            />
          </Field>
          <Field label="Czas trwania (min)" error={errors.durationMinutes}>
            <input type="number" min={1} value={form.durationMinutes} onChange={set('durationMinutes')} placeholder="150" />
          </Field>
          <Field label="Liczba miejsc" error={errors.totalSeats}>
            <input type="number" min={1} value={form.totalSeats} onChange={set('totalSeats')} placeholder="30" />
          </Field>
        </div>
        <div className="form__actions">
          <button type="submit" className="btn btn--primary" disabled={saving}>
            {editingId === null ? 'Dodaj lot' : 'Zapisz zmiany'}
          </button>
          {editingId !== null && (
            <button type="button" className="btn" onClick={reset}>
              Anuluj edycję
            </button>
          )}
        </div>
      </form>

      <div className="card">
        <h2>Loty ({flights.length})</h2>
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Numer</th>
                <th>Trasa</th>
                <th>Wylot</th>
                <th>Czas lotu</th>
                <th>Rodzaj</th>
                <th>Miejsca</th>
                <th>Zajęte miejsca</th>
                <th>Status</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {flights.length === 0 && <EmptyRow colSpan={9} text="Brak lotów" />}
              {flights.map((f) => (
                <tr key={f.id} className={editingId === f.id ? 'row--active' : undefined}>
                  <td className="mono strong">{f.flightNumber}</td>
                  <td>
                    {f.origin} → {f.destination}
                  </td>
                  <td>{formatDateTime(f.departureTime)}</td>
                  <td>{formatDuration(f.durationMinutes)}</td>
                  <td>{tripTypeLabel[f.tripType]}</td>
                  <td>
                    {f.availableSeats} / {f.totalSeats} wolnych
                  </td>
                  <td className="mono small">{f.reservedSeats.length ? f.reservedSeats.join(', ') : '—'}</td>
                  <td>
                    <StatusBadge departed={f.departed} />
                  </td>
                  <td className="actions">
                    <button
                      className="btn btn--small"
                      onClick={() => edit(f)}
                      disabled={f.departed}
                      title={f.departed ? 'Lot już się odbył – nie można go edytować' : undefined}
                    >
                      Edytuj
                    </button>
                    <button className="btn btn--small btn--danger" onClick={() => remove(f)}>
                      Usuń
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
