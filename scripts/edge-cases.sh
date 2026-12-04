#!/usr/bin/env bash
# Sprawdza przypadki brzegowe API na działającym stosie (docker compose up).
# Użycie: bash scripts/edge-cases.sh [bazowy_url]   (domyślnie http://localhost:3100/api)
set -u
B="${1:-http://localhost:3100/api}"
PASS=0
FAIL=0
RUN=$RANDOM
# "python" na Windows (Git Bash), "python3" na Linuksie / w CI
PY=$(command -v python || command -v python3)

check() { # opis, oczekiwany_kod, metoda, ścieżka, [body], [content-type]
  local desc="$1" expected="$2" method="$3" path="$4" body="${5:-}" ctype="${6:-application/json}"
  local args=(-s -o /tmp/edge_body -w "%{http_code}" -X "$method" "$B$path")
  if [ -n "$body" ]; then printf '%s' "$body" > /tmp/edge_req; args+=(-H "Content-Type: $ctype" --data-binary @/tmp/edge_req); fi
  local code
  code=$(curl "${args[@]}")
  if [ "$code" = "$expected" ]; then
    PASS=$((PASS + 1)); printf '  OK   %-3s %s\n' "$code" "$desc"
  else
    FAIL=$((FAIL + 1)); printf '  FAIL %-3s (oczekiwano %s) %s\n       %s\n' "$code" "$expected" "$desc" "$(head -c 300 /tmp/edge_body)"
  fi
}

post() { printf '%s' "$2" > /tmp/edge_req; curl -s -X POST "$B$1" -H 'Content-Type: application/json' --data-binary @/tmp/edge_req; }
# dokleja do body aktualną wersję rekordu (wymagana przy PUT - blokowanie optymistyczne)
withv() { # ścieżka zasobu, body JSON
  local v; v=$(curl -s "$B$1" | "$PY" -c "import sys,json; print(json.load(sys.stdin)['version'])")
  echo "${2%\}},\"version\":$v}"
}
json_id() { "$PY" -c "import sys,json; print(json.load(sys.stdin)['id'])"; }

future=$("$PY" -c "import datetime; print((datetime.datetime.now()+datetime.timedelta(days=10)).strftime('%Y-%m-%dT%H:%M'))")
past=$("$PY" -c "import datetime; print((datetime.datetime.now()-datetime.timedelta(days=1)).strftime('%Y-%m-%dT%H:%M'))")
fn="Q${RUN: -1}$((RUN % 9000 + 100))"
FN=$(echo "$fn" | tr a-z A-Z)

flight() { # numer, data, miejsca, [origin], [destination], [tripType]
  echo "{\"flightNumber\":\"$1\",\"origin\":\"${4:-Warszawa}\",\"destination\":\"${5:-Berlin}\",\"departureTime\":\"$2\",\"durationMinutes\":90,\"tripType\":\"${6:-ONE_WAY}\",\"totalSeats\":$3}"
}
passenger() { echo "{\"firstName\":\"${1}\",\"lastName\":\"${2}\",\"email\":\"${3}\",\"phone\":\"${4:-+48 600 100 200}\"}"; }

echo "== Loty"
FID=$(post /flights "$(flight "$fn" "$future" 5)" | json_id)
echo "  (utworzono lot $FN id=$FID)"
check "duplikat numeru lotu (inna wielkość liter)"      409 POST /flights "$(flight "$(echo "$fn" | tr A-Z a-z)" "$future" 5)"
check "lot w przeszłości"                                400 POST /flights "$(flight "ZZ1" "$past" 5)"
check "wylot = przylot"                                  400 POST /flights "$(flight "ZZ2" "$future" 5 Berlin " berlin ")"
check "0 miejsc"                                         400 POST /flights "$(flight "ZZ3" "$future" 0)"
check "ujemny czas lotu"                                 400 POST /flights '{"flightNumber":"ZZ4","origin":"A","destination":"B","departureTime":"'"$future"'","durationMinutes":-5,"tripType":"ONE_WAY","totalSeats":5}'
check "nieznany typ lotu"                                400 POST /flights "$(flight "ZZ5" "$future" 5 A B THERE_AND_BACK)"
check "typ lotu małymi literami (round_trip)"            201 POST /flights "$(flight "Z$((RUN % 900 + 10))" "$future" 5 Gdańsk Kraków round_trip)"
check "zła data"                                         400 POST /flights "$(flight "ZZ6" "2026-13-45T99:99" 5)"
check "pusta data"                                       400 POST /flights "$(flight "ZZ7" "" 5)"
check "brak body"                                        400 POST /flights
check "pusty JSON {}"                                    400 POST /flights '{}'
check "uszkodzony JSON"                                  400 POST /flights '{"flightNumber": '
check "tablica zamiast obiektu"                          400 POST /flights '[1,2]'
check "liczba miejsc jako tekst"                         400 POST /flights '{"flightNumber":"ZZ8","origin":"A","destination":"B","departureTime":"'"$future"'","durationMinutes":5,"tripType":"ONE_WAY","totalSeats":"dużo"}'
check "Content-Type text/plain"                          415 POST /flights "$(flight "ZZ9" "$future" 5)" text/plain
check "nieistniejący lot"                                404 GET /flights/999999
check "id nienumeryczne"                                 400 GET /flights/abc
check "metoda PATCH"                                     405 PATCH /flights/$FID '{}'
check "nieznany endpoint"                                404 GET /nie-ma-takiego
check "miejsce wylotu ze znakami sterującymi"            400 POST /flights '{"flightNumber":"ZY1","origin":"War\nszawa","destination":"B","departureTime":"'"$future"'","durationMinutes":5,"tripType":"ONE_WAY","totalSeats":5}'
check "edycja na datę w przeszłości"                     400 PUT /flights/$FID "$(withv /flights/$FID "$(flight "$fn" "$past" 5)")"
check "edycja lotu, który się odbył (demo id=4)"         409 PUT /flights/4 "$(withv /flights/4 "$(flight LO3803 "$future" 20 Gdańsk Warszawa)")"

echo "== Pasażerowie"
email="edge$RUN@example.com"
P1=$(post /passengers "$(passenger Ewa Testowa "$email")" | json_id)
P2=$(post /passengers "$(passenger Adam Testowy "b$email")" | json_id)
echo "  (utworzono pasażerów id=$P1, $P2)"
check "duplikat emaila (wielkie litery)"                 409 POST /passengers "$(passenger Ewa Inna "$(echo "$email" | tr a-z A-Z)")"
check "zły email"                                        400 POST /passengers "$(passenger Ewa Testowa "ewa@")"
check "email bez domeny najwyższego poziomu"             400 POST /passengers "$(passenger Ewa Testowa "ewa@localhost")"
check "telefon z literami"                               400 POST /passengers "$(passenger Ewa Testowa "x$email" "+48 abc")"
check "telefon za krótki"                                400 POST /passengers "$(passenger Ewa Testowa "y$email" "123")"
check "imię ze spacjami tylko"                           400 POST /passengers "$(passenger "   " Testowa "z$email")"
check "imię z cyframi"                                   400 POST /passengers "$(passenger "Ewa123" Testowa "w$email")"
check "imię 51 znaków"                                   400 POST /passengers "$(passenger "$(printf 'a%.0s' {1..51})" Testowa "v$email")"
check "polskie znaki i nazwisko dwuczłonowe"             201 POST /passengers "$(passenger "Łucja" "Żółć-Ąbecka" "u$email")"
check "nazwisko z apostrofem"                            201 POST /passengers "$(passenger "Sean" "O'Brien" "t$email")"
check "edycja: zmiana emaila na zajęty"                  409 PUT /passengers/$P2 "$(withv /passengers/$P2 "$(passenger Adam Testowy "$email")")"
check "edycja: ten sam email (bez zmiany)"               200 PUT /passengers/$P1 "$(withv /passengers/$P1 "$(passenger Ewa Testowa "$email")")"
check "nieistniejący pasażer"                            404 GET /passengers/999999

echo "== Rezerwacje"
res() { echo "{\"flightId\":$1,\"passengerId\":$2,\"seatNumber\":$3}"; }
R1=$(post /reservations "$(res "$FID" "$P1" 1)" | json_id)
echo "  (utworzono rezerwację id=$R1)"
check "zajęte miejsce"                                   409 POST /reservations "$(res "$FID" "$P2" 1)"
check "ten sam pasażer drugi raz na lot"                 409 POST /reservations "$(res "$FID" "$P1" 2)"
check "miejsce 0"                                        400 POST /reservations "$(res "$FID" "$P2" 0)"
check "miejsce ujemne"                                   400 POST /reservations "$(res "$FID" "$P2" -3)"
check "miejsce poza samolotem (6 z 5)"                   400 POST /reservations "$(res "$FID" "$P2" 6)"
check "miejsce ogromne (przepełnienie int)"              400 POST /reservations "$(res "$FID" "$P2" 99999999999)"
check "miejsce ułamkowe"                                 400 POST /reservations "$(res "$FID" "$P2" 2.5)"
check "brak lotu w żądaniu"                              400 POST /reservations "{\"passengerId\":$P2,\"seatNumber\":2}"
check "nieistniejący lot"                                404 POST /reservations "$(res 999999 "$P2" 2)"
check "nieistniejący pasażer"                            404 POST /reservations "$(res "$FID" 999999 2)"
check "lot, który się odbył (demo id=4)"                 409 POST /reservations "$(res 4 "$P2" 1)"
check "edycja: zmiana na wolne miejsce"                  200 PUT /reservations/$R1 "$(withv /reservations/$R1 "$(res "$FID" "$P1" 3)")"
check "edycja: zostawienie własnego miejsca"             200 PUT /reservations/$R1 "$(withv /reservations/$R1 "$(res "$FID" "$P1" 3)")"
check "zmniejszenie liczby miejsc poniżej zajętego (3)"  409 PUT /flights/$FID "$(withv /flights/$FID "$(flight "$fn" "$future" 2)")"
check "usunięcie lotu z rezerwacjami"                    409 DELETE /flights/$FID
check "usunięcie pasażera z rezerwacjami"                409 DELETE /passengers/$P1
check "filtr po locie"                                   200 GET "/reservations?flightId=$FID"
check "filtr po locie i pasażerze"                       200 GET "/reservations?flightId=$FID&passengerId=$P2"
check "filtr: zły parametr"                              400 GET "/reservations?flightId=abc"
check "wyszukanie po numerze nieistniejącym"             404 GET /reservations/number/PGL-XXXXXX

both=$(curl -s "$B/reservations?flightId=$FID&passengerId=$P2" | "$PY" -c "import sys,json; print(len(json.load(sys.stdin)))")
if [ "$both" = "0" ]; then PASS=$((PASS + 1)); echo "  OK       filtr lot+pasażer zwraca tylko pasujące (0)"; else FAIL=$((FAIL + 1)); echo "  FAIL     filtr lot+pasażer zwrócił $both rezerwacji zamiast 0"; fi

echo "== Wersje (blokowanie optymistyczne)"
old=$(withv /passengers/$P1 "$(passenger Ewa Pierwsza "$email")")
check "edycja z aktualną wersją"                         200 PUT /passengers/$P1 "$old"
check "druga edycja tą samą (już nieaktualną) wersją"    409 PUT /passengers/$P1 "${old/Pierwsza/Druga}"
if grep -q STALE_VERSION /tmp/edge_body; then PASS=$((PASS + 1)); echo "  OK       odpowiedź zawiera code=STALE_VERSION"; else FAIL=$((FAIL + 1)); echo "  FAIL     brak code=STALE_VERSION: $(cat /tmp/edge_body)"; fi
last=$(curl -s "$B/passengers/$P1" | "$PY" -c "import sys,json; print(json.load(sys.stdin)['lastName'])")
if [ "$last" = "Pierwsza" ]; then PASS=$((PASS + 1)); echo "  OK       zmiany pierwszej osoby nie zostały nadpisane"; else FAIL=$((FAIL + 1)); echo "  FAIL     nazwisko po konflikcie: $last"; fi
check "edycja bez wersji"                                400 PUT /passengers/$P1 "$(passenger Ewa Bezwersji "$email")"
check "edycja rezerwacji nieaktualną wersją"             409 PUT /reservations/$R1 "$(res "$FID" "$P1" 4 | sed 's/}$/,"version":0}/')"

echo "== Równoczesne edycje tego samego pasażera tą samą wersją (10 naraz)"
body=$(withv /passengers/$P2 "$(passenger Adam Rownolegly "b$email")")
printf '%s' "$body" > /tmp/edge_put
rm -f /tmp/edge_put_*
for i in $(seq 0 9); do
  curl -s -o /dev/null -w "%{http_code}
" -X PUT "$B/passengers/$P2" -H 'Content-Type: application/json'     --data-binary @/tmp/edge_put > "/tmp/edge_put_$i" &
done
wait
ok=$(cat /tmp/edge_put_* | grep -c '^200$')
stale=$(cat /tmp/edge_put_* | grep -c '^409$')
if [ "$ok" = "1" ] && [ "$stale" = "9" ]; then
  PASS=$((PASS + 1)); echo "  OK       dokładnie 1x200 i 9x409"
else
  FAIL=$((FAIL + 1)); echo "  FAIL     200: $ok, 409: $stale, inne: $(cat /tmp/edge_put_* | grep -v -E '^(200|409)$' | tr '
' ' ')"
fi

echo "== Równoczesne rezerwacje tego samego miejsca (10 pasażerów naraz, miejsce 5)"
ids=()
for i in $(seq 1 10); do
  ids+=("$(post /passengers "$(passenger Rownoczesny Pasazer "race$i.$email")" | json_id)")
done
rm -f /tmp/edge_race_*
for i in $(seq 0 9); do
  curl -s -o /dev/null -w "%{http_code}\n" -X POST "$B/reservations" -H 'Content-Type: application/json' \
    -d "$(res "$FID" "${ids[$i]}" 5)" > "/tmp/edge_race_$i" &
done
wait
created=$(cat /tmp/edge_race_* | grep -c '^201$')
conflicts=$(cat /tmp/edge_race_* | grep -c '^409$')
if [ "$created" = "1" ] && [ "$conflicts" = "9" ]; then
  PASS=$((PASS + 1)); echo "  OK       dokładnie 1x201 i 9x409"
else
  FAIL=$((FAIL + 1)); echo "  FAIL     201: $created, 409: $conflicts, inne: $(cat /tmp/edge_race_* | grep -v -E '^(201|409)$' | tr '\n' ' ')"
fi
seat5=$(curl -s "$B/reservations?flightId=$FID" | "$PY" -c "import sys,json; print(sum(1 for r in json.load(sys.stdin) if r['seatNumber']==5))")
if [ "$seat5" = "1" ]; then PASS=$((PASS + 1)); echo "  OK       w bazie jest 1 rezerwacja miejsca 5"; else FAIL=$((FAIL + 1)); echo "  FAIL     w bazie $seat5 rezerwacji miejsca 5"; fi

echo
echo "Wynik: $PASS OK, $FAIL FAIL"
[ "$FAIL" = "0" ]
