import type { ReactNode } from 'react';

export type Notify = (message: string, kind?: 'success' | 'error') => void;

export function Field({ label, error, children }: { label: string; error?: string; children: ReactNode }) {
  return (
    <label className={`field${error ? ' field--error' : ''}`}>
      <span className="field__label">{label}</span>
      {children}
      {error && <span className="field__error">{error}</span>}
    </label>
  );
}

export function StatusBadge({ departed }: { departed: boolean }) {
  return departed ? (
    <span className="badge badge--muted">Odbył się</span>
  ) : (
    <span className="badge badge--ok">Zaplanowany</span>
  );
}

export function EmptyRow({ colSpan, text }: { colSpan: number; text: string }) {
  return (
    <tr>
      <td colSpan={colSpan} className="empty">
        {text}
      </td>
    </tr>
  );
}
