-- Wersja rekordu do blokowania optymistycznego (JPA @Version): zwiększana przy każdym zapisie.
-- Modyfikacja z nieaktualną wersją kończy się HTTP 409 zamiast cichego nadpisania cudzych zmian.
ALTER TABLE flights ADD COLUMN version BIGINT DEFAULT 0 NOT NULL;
ALTER TABLE passengers ADD COLUMN version BIGINT DEFAULT 0 NOT NULL;
ALTER TABLE reservations ADD COLUMN version BIGINT DEFAULT 0 NOT NULL;
