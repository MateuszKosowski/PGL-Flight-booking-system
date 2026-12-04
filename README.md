# System rezerwacji lotów – PGL

[![CI/CD](https://github.com/MateuszKosowski/PGL-Flight-booking-system/actions/workflows/ci.yml/badge.svg)](https://github.com/MateuszKosowski/PGL-Flight-booking-system/actions/workflows/ci.yml)
![Java 21](https://img.shields.io/badge/Java-21-orange)
![Spring Boot 3.5](https://img.shields.io/badge/Spring%20Boot-3.5-6db33f)
![React 19](https://img.shields.io/badge/React-19-61dafb)
![Docker](https://img.shields.io/badge/Docker-compose-2496ed)

Prosty system rezerwacji lotów oparty o operacje CRUD na **lotach**, **pasażerach** i **rezerwacjach**.
Backend w Javie (Spring Boot), frontend w React, całość uruchamiana jednym poleceniem przez Docker Compose.

## Zadanie

Napisać w Javie program do rezerwacji lotów oparty o operacje CRUD, z możliwością tworzenia, odczytu,
modyfikacji i usuwania lotów, pasażerów i rezerwacji.

- **Lot:** miejsce wylotu i przylotu, czas trwania, numer lotu, lot w jedną stronę lub z powrotem, numer miejsca przypisanego do rezerwacji.
- **Pasażer:** imię, nazwisko, adres email, numer telefonu.
- **Rezerwacja:** numer rezerwacji, numer lotu, wybrane miejsce, imię i nazwisko, email i telefon pasażera, czy wylot już się odbył.
- Przy tworzeniu rezerwacji trzeba sprawdzić, czy miejsce nie jest już zarezerwowane.
- Po utworzeniu rezerwacji pasażer dostaje mail z numerem rezerwacji, numerem lotu i datą wylotu.
- Mile widziane: testy jednostkowe, obsługa błędów i walidacja danych. Wymagane: dokumentacja i instrukcja uruchomienia.
  Opcjonalnie: frontend.

Sposób rozstrzygnięcia niejasności w treści zadania opisuje sekcja [Decyzje projektowe](#decyzje-projektowe).

## Funkcje

- dodawanie, odczyt, modyfikacja i usuwanie lotów, pasażerów i rezerwacji (REST API + UI),
- **kontrola zajętości miejsc** – nie da się zarezerwować miejsca, które jest już zajęte
  (sprawdzenie w serwisie + unikalny indeks `(flight_id, seat_number)` w bazie, który chroni też przed równoczesnymi żądaniami),
- **mail z potwierdzeniem** po utworzeniu rezerwacji (numer rezerwacji, numer lotu, data wylotu, trasa, miejsce),
- informacja, czy wylot już się odbył (liczona z daty wylotu),
- walidacja danych wejściowych i czytelne komunikaty błędów (format RFC 9457 `application/problem+json`),
- interaktywny plan miejsc w UI, wyszukiwarka rezerwacji,
- **ochrona przed nadpisaniem cudzych zmian** przy równoczesnej edycji (blokowanie optymistyczne, `version`),
- testy jednostkowe i integracyjne (50 testów, w tym równoczesne rezerwacje tego samego miejsca i równoczesne edycje),
- skrypt sprawdzający 65 przypadków brzegowych API na działającym stosie (`scripts/edge-cases.sh`),
- dokumentacja API w Swagger UI.

## Technologie

| Warstwa  | Technologia |
|----------|-------------|
| Backend  | Java 21, Spring Boot 3.5 (Web, Data JPA, Validation, Mail), Flyway, springdoc-openapi |
| Baza     | PostgreSQL 17 (w Dockerze), H2 w pamięci (testy i uruchomienie lokalne) |
| Mail     | Spring Mail + [Mailpit](https://mailpit.axllent.org/) – testowy serwer SMTP z podglądem w przeglądarce |
| Frontend | React 19, TypeScript, Vite; serwowany przez nginx |
| Testy    | JUnit 5, Mockito, AssertJ, Spring MockMvc |
| CI/CD    | GitHub Actions, obrazy Dockera w GitHub Container Registry |

---

## Uruchomienie (Docker) – zalecane

Wymagany jest tylko **Docker** (Docker Desktop / Docker Engine z Compose v2).

```bash
docker compose up -d --build --wait
```

(`--wait` czeka, aż wszystkie kontenery będą gotowe). Pierwsze uruchomienie trwa kilka minut, bo pobierają się obrazy i zależności. Potem:

| Co | Adres |
|----|-------|
| **Aplikacja (UI)** | http://localhost:3100 |
| Skrzynka z mailami (Mailpit) | http://localhost:8025 |
| Swagger UI (dokumentacja API) | http://localhost:8090/swagger-ui.html |
| REST API | http://localhost:8090/api/... (lub przez UI: http://localhost:3100/api/...) |

Przy pierwszym starcie baza wypełnia się przykładowymi danymi: 4 loty (jeden już się odbył),
3 pasażerów i kilka rezerwacji. Każda nowa rezerwacja trafia jako mail do Mailpita.

Zatrzymanie:

```bash
docker compose down        # zatrzymuje kontenery, dane w bazie zostają
docker compose down -v     # dodatkowo usuwa bazę danych
```

Jeśli któryś port jest zajęty, można go zmienić zmiennymi środowiskowymi `FRONTEND_PORT`,
`BACKEND_PORT` i `MAILPIT_PORT`, np. w pliku `.env` obok `docker-compose.yml`:

```
FRONTEND_PORT=3000
BACKEND_PORT=8080
```

## Testy

Lokalnie (wystarczy JDK 21+, Maven pobierze się sam przez Maven Wrapper):

```bash
cd backend
./mvnw test          # Windows: mvnw.cmd test
```

Albo bez instalowania Javy, w kontenerze:

```bash
docker run --rm -v "$(pwd)/backend:/app" -w /app maven:3.9-eclipse-temurin-21 mvn -B test
```

Co jest przetestowane:

- `ReservationServiceTest` – logika rezerwacji: zajęte miejsce, miejsce spoza samolotu, lot, który już się odbył,
  druga rezerwacja tego samego pasażera na ten sam lot, zmiana miejsca, publikacja zdarzenia wysyłki maila,
- `FlightServiceTest`, `PassengerServiceTest` – unikalność numeru lotu i adresu email, blokada usunięcia
  lotu lub pasażera z rezerwacjami, blokada zmniejszenia liczby miejsc poniżej zajętych,
- `ReservationMailNotifierTest` – treść maila (numer rezerwacji, numer lotu, data wylotu), błąd SMTP nie przerywa działania,
- `FlightControllerTest` – walidacja żądań i kody HTTP (400/404/409, nagłówek `Location`),
- `FlightControllerTest` obejmuje też: datę w przeszłości, niedozwolone znaki, 415 dla nie-JSON-a, 405, uszkodzony JSON,
  komunikat „pole wymagane” mający pierwszeństwo przy pustych polach,
- `ReservationApiIntegrationTest` – pełny przepływ przez HTTP na prawdziwym kontekście Springa
  i bazie H2 z migracjami Flyway: lot → pasażer → rezerwacja → mail → konflikt miejsca → modyfikacja → anulowanie → usunięcie;
  dodatkowo **10 równoczesnych prób rezerwacji tego samego miejsca** (dokładnie jedna się udaje, reszta dostaje 409),
  odrzucenie miejsca ułamkowego (`2.5`), polskie i wieloczłonowe nazwiska;
  **dwie osoby edytujące tego samego pasażera** (druga dostaje 409 `STALE_VERSION`, zmiany pierwszej zostają)
  oraz **10 równoczesnych edycji lotu tą samą wersją** (dokładnie jedna się udaje).

### Przypadki brzegowe na działającym stosie

Po `docker compose up` można sprawdzić API (PostgreSQL + nginx) skryptem z 65 przypadkami brzegowymi:
duplikaty, błędne typy i formaty danych, uszkodzony JSON, zły Content-Type, nieistniejące zasoby,
loty w przeszłości, miejsca spoza samolotu, przepełnienie liczby, blokady usuwania, edycja nieaktualną wersją,
10 równoczesnych rezerwacji jednego miejsca i 10 równoczesnych edycji jednego rekordu.

```bash
bash scripts/edge-cases.sh
```

Skrypt wymaga `bash`, `curl` i `python`/`python3` (na Windows: Git Bash).

## CI/CD

Workflow [`.github/workflows/ci.yml`](.github/workflows/ci.yml) uruchamia się przy każdym pushu i pull requeście:

| Etap | Co robi |
|------|---------|
| **Backend** | `./mvnw verify` – wszystkie testy jednostkowe i integracyjne, raport testów jako artefakt |
| **Frontend** | `npm ci` + `npm run build` – sprawdzenie typów TypeScript i build produkcyjny |
| **E2E** | `docker compose up --build --wait`, czyli cały stos (PostgreSQL, Mailpit, backend, nginx z frontendem), następnie `scripts/edge-cases.sh` (65 przypadków brzegowych) i sprawdzenie, że mail dotarł do skrzynki |
| **Publikacja** | tylko po pushu na `main` lub tagu `v*`, gdy wszystko powyżej przeszło: obrazy `backend` i `frontend` trafiają do GitHub Container Registry (`ghcr.io/mateuszkosowski/pgl-flight-booking-system-backend` / `-frontend`) z tagami `latest`, `sha-…` i wersją z tagu |

## Uruchomienie bez Dockera (tryb deweloperski)

Backend (JDK 21+) – używa bazy H2 w pamięci, więc nic więcej nie trzeba instalować:

```bash
cd backend
./mvnw spring-boot:run      # Windows: mvnw.cmd spring-boot:run
```

API działa na http://localhost:8080. Maile wysyłane są na `localhost:1025`; bez działającego Mailpita
wysyłka się nie powiedzie, co jest logowane, ale rezerwacja i tak zostaje zapisana.
Samego Mailpita można uruchomić poleceniem `docker compose up -d mailpit`.

Frontend (Node 20+):

```bash
cd frontend
npm install
npm run dev
```

UI działa na http://localhost:5173, a żądania `/api` są przekierowywane do backendu na porcie 8080.

---

## API

Wszystkie endpointy przyjmują i zwracają JSON. Pełna dokumentacja jest w Swagger UI.

| Metoda | Ścieżka | Opis |
|--------|---------|------|
| GET    | `/api/flights` | lista lotów (z zajętymi miejscami i statusem) |
| GET    | `/api/flights/{id}` | szczegóły lotu |
| POST   | `/api/flights` | dodanie lotu |
| PUT    | `/api/flights/{id}` | modyfikacja lotu |
| DELETE | `/api/flights/{id}` | usunięcie lotu (tylko bez rezerwacji) |
| GET    | `/api/passengers` | lista pasażerów |
| GET    | `/api/passengers/{id}` | dane pasażera |
| POST   | `/api/passengers` | dodanie pasażera |
| PUT    | `/api/passengers/{id}` | modyfikacja pasażera |
| DELETE | `/api/passengers/{id}` | usunięcie pasażera (tylko bez rezerwacji) |
| GET    | `/api/reservations?flightId=&passengerId=` | lista rezerwacji (filtry opcjonalne) |
| GET    | `/api/reservations/{id}` | szczegóły rezerwacji |
| GET    | `/api/reservations/number/{numer}` | wyszukanie po numerze, np. `PGL-AB12CD` |
| POST   | `/api/reservations` | utworzenie rezerwacji + wysyłka maila |
| PUT    | `/api/reservations/{id}` | zmiana lotu, pasażera lub miejsca |
| DELETE | `/api/reservations/{id}` | anulowanie rezerwacji |

Przykład:

```bash
curl -X POST http://localhost:8090/api/reservations \
  -H "Content-Type: application/json" \
  -d '{"flightId": 1, "passengerId": 3, "seatNumber": 7}'
```

```json
{
  "id": 5,
  "reservationNumber": "PGL-8NEVKC",
  "flightNumber": "LO281",
  "origin": "Warszawa (WAW)",
  "destination": "Londyn (LHR)",
  "departureTime": "2026-12-07T07:15:00",
  "seatNumber": 7,
  "passengerFullName": "Maria Wiśniewska",
  "passengerEmail": "maria.wisniewska@example.com",
  "passengerPhone": "+48 692 444 555",
  "departed": false,
  "...": "..."
}
```

Odpowiedź przy zajętym miejscu (HTTP 409):

```json
{
  "title": "Konflikt",
  "status": 409,
  "detail": "Miejsce nr 7 w locie LO281 jest już zarezerwowane"
}
```

Kody odpowiedzi: `201` utworzono, `204` usunięto, `400` błąd walidacji (z polem `errors`: pole → komunikat),
`404` nie znaleziono, `405` zła metoda, `415` treść nie jest JSON-em, `409` konflikt z aktualnym stanem danych.

### Modyfikacja (PUT) i pole `version`

Każdy lot, pasażer i rezerwacja w odpowiedzi ma pole `version`, które rośnie przy każdej zmianie.
Żądanie `PUT` musi zawierać `version` z ostatniego odczytu. Jeśli rekord zmienił się w międzyczasie,
zmiany nie są zapisywane i API zwraca:

```json
{
  "title": "Nieaktualne dane",
  "status": 409,
  "detail": "Dane pasażera Jan Kowalski zostały w międzyczasie zmienione przez kogoś innego. Odśwież dane i spróbuj ponownie.",
  "code": "STALE_VERSION"
}
```

UI w takiej sytuacji wczytuje do formularza aktualne dane i prosi o ponowne wprowadzenie zmian.
`PUT` bez pola `version` zwraca `400`.

## Decyzje projektowe

Treść zadania zostawia kilka kwestii otwartych. Przyjęte rozwiązania:

1. **Data wylotu w locie.** Mail ma zawierać datę wylotu, a w opisie lotu jej nie ma, więc lot dostał pole
   `departureTime`. Z niego liczone jest pole „czy wylot już się odbył” (`departed`), zamiast ręcznie ustawianej flagi,
   która mogłaby się rozjechać z rzeczywistością.
2. **Miejsca w locie.** Lot ma liczbę miejsc (`totalSeats`), a miejsca są numerowane od 1 do N.
   „Numer miejsca przypisanego do rezerwacji” jest zapisany w rezerwacji, a lot zwraca listę zajętych miejsc
   (`reservedSeats`). Jeden lot ma wiele rezerwacji, więc pojedyncze pole „numer miejsca” w locie nie miałoby sensu.
3. **Dane pasażera w rezerwacji.** Rezerwacja wskazuje na pasażera i lot (klucze obce) zamiast kopiować
   imię, nazwisko, email i telefon. API zwraca rezerwację ze wszystkimi tymi polami, więc zawiera ona wszystko,
   czego wymaga treść zadania, a zmiana np. telefonu pasażera jest widoczna od razu we wszystkich jego rezerwacjach.
4. **Usuwanie.** Lotu ani pasażera z rezerwacjami nie da się usunąć (HTTP 409). Najpierw trzeba anulować
   rezerwacje. To chroni przed przypadkowym skasowaniem cudzych rezerwacji.
5. **Dodatkowe reguły:** nowy lot (i zmieniona data lotu) musi być w przyszłości; lotu, który już się odbył, nie można
   edytować ani na niego rezerwować; nie można modyfikować rezerwacji na lot, który już się odbył (można ją usunąć);
   jeden pasażer może mieć tylko jedno miejsce w danym locie; liczby miejsc w locie nie można zmniejszyć
   poniżej najwyższego zajętego miejsca; numer lotu i email pasażera są unikalne (bez względu na wielkość liter);
   imiona i nazwiska mogą zawierać tylko litery (także polskie), spacje, myślniki i apostrofy.
6. **Wysyłka maila** odbywa się asynchronicznie i dopiero po zatwierdzeniu transakcji
   (`@TransactionalEventListener(AFTER_COMMIT)` + `@Async`). Mail nie wyjdzie dla rezerwacji, której zapis się nie powiódł,
   a wolny lub niedostępny serwer SMTP nie blokuje odpowiedzi i nie anuluje rezerwacji.
7. **Równoczesna edycja (blokowanie optymistyczne).** Encje mają kolumnę `version` (JPA `@Version`, migracja
   `V2__optimistic_locking.sql`). Serwis porównuje wersję z żądania z aktualną, więc klient z nieaktualnymi danymi
   dostaje 409 `STALE_VERSION`. Gdy dwa żądania z tą samą, aktualną wersją przyjdą w tym samym momencie,
   rozstrzyga baza (`UPDATE ... WHERE version = ?`) i przegrany również dostaje 409. Rezerwacja miejsca nie zmienia
   wersji lotu, więc tworzenie rezerwacji nie blokuje edycji lotu. Usuwanie nie wymaga wersji.
8. **Uproszczenia:** numer lotu jest unikalny w systemie (w rzeczywistości ten sam numer lata codziennie);
   czasy są przechowywane jako czas lokalny bez strefy; brak uwierzytelniania.

## Struktura projektu

```
.github/workflows/ci.yml          CI/CD (testy, build, e2e w Dockerze, publikacja obrazów)
backend/                          Spring Boot (mvnw - Maven Wrapper)
  src/main/java/pl/pgl/reservations/
    flight/                       encja, repozytorium, serwis, kontroler, DTO lotów
    passenger/                    ... pasażerów
    reservation/                  ... rezerwacji (logika zajętości miejsc)
    notification/                 zdarzenie i wysyłka maila
    common/                       wyjątki i globalna obsługa błędów
    config/                       dane demonstracyjne
  src/main/resources/
    application.yml
    db/migration/V1__init.sql     schemat bazy (Flyway)
  src/test/java/...               testy
frontend/                         React + Vite
  src/components/                 widoki: Rezerwacje, Loty, Pasażerowie
  src/api.ts                      klient REST
  nginx.conf                      serwowanie UI + proxy /api -> backend
docker-compose.yml                PostgreSQL, Mailpit, backend, frontend
scripts/edge-cases.sh             test przypadków brzegowych na działającym stosie
```

## Rozwiązywanie problemów

- **`port is already allocated`** – port jest zajęty przez inną aplikację; ustaw inny w `.env` (patrz wyżej).
- **Maven: `PKIX path building failed`** przy pobieraniu zależności – zwykle antywirus lub proxy przechwytuje HTTPS
  swoim certyfikatem. Na Windows pomaga skorzystanie z magazynu certyfikatów systemu:
  `set MAVEN_OPTS=-Djavax.net.ssl.trustStoreType=Windows-ROOT` (PowerShell: `$env:MAVEN_OPTS="-Djavax.net.ssl.trustStoreType=Windows-ROOT"`),
  albo uruchomienie testów w kontenerze (patrz „Testy”).
