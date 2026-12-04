import { useEffect, useState, type FormEvent } from 'react';
import { api, ApiError, isStaleVersion } from '../api';
import type { Passenger, PassengerInput } from '../types';
import { EmptyRow, Field, type Notify } from './common';

const emptyForm: PassengerInput = { firstName: '', lastName: '', email: '', phone: '' };

export function PassengersPage({ notify }: { notify: Notify }) {
  const [passengers, setPassengers] = useState<Passenger[]>([]);
  const [form, setForm] = useState<PassengerInput>(emptyForm);
  const [editingId, setEditingId] = useState<number | null>(null);
  const [editingVersion, setEditingVersion] = useState<number | null>(null);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [saving, setSaving] = useState(false);

  const load = () =>
    api.passengers
      .list()
      .then(setPassengers)
      .catch((e: ApiError) => notify(e.message, 'error'));

  useEffect(() => {
    load();
  }, []);

  const set = (key: keyof PassengerInput) => (e: { target: { value: string } }) =>
    setForm((f) => ({ ...f, [key]: e.target.value }));

  const reset = () => {
    setForm(emptyForm);
    setEditingId(null);
    setEditingVersion(null);
    setErrors({});
  };

  const edit = (p: Passenger) => {
    setEditingId(p.id);
    setEditingVersion(p.version);
    setErrors({});
    setForm({ firstName: p.firstName, lastName: p.lastName, email: p.email, phone: p.phone });
  };

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    setSaving(true);
    try {
      if (editingId === null) {
        const created = await api.passengers.create(form);
        notify(`Dodano pasażera ${created.firstName} ${created.lastName}`);
      } else {
        await api.passengers.update(editingId, { ...form, version: editingVersion });
        notify('Zapisano dane pasażera');
      }
      reset();
      await load();
    } catch (err) {
      if (isStaleVersion(err) && editingId !== null) {
        notify('Ktoś w międzyczasie zmienił dane tego pasażera. Wczytano aktualne dane – wprowadź swoje zmiany ponownie.', 'error');
        await load();
        await api.passengers.get(editingId).then(edit).catch(reset);
        return;
      }
      const apiError = err as ApiError;
      setErrors(apiError.fieldErrors ?? {});
      notify(apiError.message, 'error');
    } finally {
      setSaving(false);
    }
  };

  const remove = async (p: Passenger) => {
    if (!confirm(`Usunąć pasażera ${p.firstName} ${p.lastName}?`)) return;
    try {
      await api.passengers.remove(p.id);
      notify(`Usunięto pasażera ${p.firstName} ${p.lastName}`);
      if (editingId === p.id) reset();
      await load();
    } catch (err) {
      notify((err as ApiError).message, 'error');
    }
  };

  return (
    <div className="page">
      <form className="card form" onSubmit={submit} noValidate>
        <h2>{editingId === null ? 'Nowy pasażer' : 'Edycja pasażera'}</h2>
        <div className="form__grid">
          <Field label="Imię" error={errors.firstName}>
            <input value={form.firstName} onChange={set('firstName')} placeholder="Anna" />
          </Field>
          <Field label="Nazwisko" error={errors.lastName}>
            <input value={form.lastName} onChange={set('lastName')} placeholder="Nowak" />
          </Field>
          <Field label="Adres email" error={errors.email}>
            <input type="email" value={form.email} onChange={set('email')} placeholder="anna.nowak@example.com" />
          </Field>
          <Field label="Numer telefonu" error={errors.phone}>
            <input type="tel" value={form.phone} onChange={set('phone')} placeholder="+48 600 100 200" />
          </Field>
        </div>
        <div className="form__actions">
          <button type="submit" className="btn btn--primary" disabled={saving}>
            {editingId === null ? 'Dodaj pasażera' : 'Zapisz zmiany'}
          </button>
          {editingId !== null && (
            <button type="button" className="btn" onClick={reset}>
              Anuluj edycję
            </button>
          )}
        </div>
      </form>

      <div className="card">
        <h2>Pasażerowie ({passengers.length})</h2>
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Imię i nazwisko</th>
                <th>Email</th>
                <th>Telefon</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {passengers.length === 0 && <EmptyRow colSpan={4} text="Brak pasażerów" />}
              {passengers.map((p) => (
                <tr key={p.id} className={editingId === p.id ? 'row--active' : undefined}>
                  <td className="strong">
                    {p.firstName} {p.lastName}
                  </td>
                  <td>{p.email}</td>
                  <td className="mono">{p.phone}</td>
                  <td className="actions">
                    <button className="btn btn--small" onClick={() => edit(p)}>
                      Edytuj
                    </button>
                    <button className="btn btn--small btn--danger" onClick={() => remove(p)}>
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
