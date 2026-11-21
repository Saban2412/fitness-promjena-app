# Sprint 1 · System Design & Project Setup

**Cilj** — Drugi član može pripremiti praznu razvojnu bazu, izgraditi sva tri Java modula i pokrenuti početni JavaFX ekran iz preuzetog Windows paketa.

**Voditelj** — Emir Šabanović · **Ciljna verzija** — v0.1.0 · **Početni plan** — 9 kartica / 18 SP

**Status zapisa** — Radna verzija za S1-9. Prije spajanja zamijeniti polja u uglastim zagradama provjerenim podacima. Kada dokaz nedostaje, navesti šta je otvoreno, ko ga pribavlja i do kada.

| Podatak | Vrijednost |
|---|---|
| Period sprinta prema YouTracku | 16.11. - 21.11. |
| Datum reviewa i retrospektive | 21.11.2026. |
| Prisutni članovi i predstavnik partnera | Emir, Delila, Adna i Azra |
| YouTrack sprint  | Sprint 1 |

## 1. Pregled kartica

| Plan | Nosilac | SP | Šta je poznato i koji dokaz dodati |
|---|---|---:|---|
| S1-1 · Organizacija projekta | Emir | 1 | Prijavljeno Done. Scrum plan i veza YouTrack–GitHub |
| S1-2 · Potvrda MVP-a | Emir | 2 | Prijavljeno Done. Potvrditi MVP i korisničke tokove s trenerom |
| S1-3 · Arhitektura | Emir | 2 | Prijavljeno Done. Pregled arhitekture i projektnih dijagrama |
| S1-4 · MySQL i Flyway | Delila | 2 | Prijavljen uspješan prolaz. Provjeriti V1 shemu i Flyway migraciju (+ razvojna baza) |
| S1-5 · Maven i Java 25 | Emir | 3 | Prijavljen uspješan prolaz. Java 25 i Maven multi-module projekat (+ wrapper) |
| S1-6 · JavaFX | Azra | 2 | Početna JavaFX aplikacija (prazan prozor, pokreće se iz paketa) |
| S1-7 · CI i JUnit | Adna | 3 | Lokalni clean test je prošao. CI: build i JUnit testovi kroz GitHub Actions |
| S1-8 · Distribucija | Adna | 2 | CD: prvi distribucijski paket kao artefakt |
| S1-9 · Review i retrospektiva | Emir | 1 | Sprint review i retrospektiva |

## 2. Sprint Review

**Dostupni lokalni rezultat.** U ispisu komande `./mvnw clean test` za `0.1.0-SNAPSHOT` Maven je prijavio BUILD SUCCESS. Klasa `ba.fitnesspromjena.core.DatabaseMigrationResourceTest` izvršila je 2 testa, uz 0 neuspjeha, 0 grešaka i 0 preskočenih. Za CI i distribuciju evidentirati njihove zasebne rezultate.

| Demonstracija | Ko pokazuje |
|---|---|
| Veza YouTrack kartica → commit → PR | Emir | 
| Prazna baza → V1 → validate → ponovljeni migrate | Delila | 
| Početni JavaFX ekran i FXML poruka | Azra | 
| Pad JUnit testa i prolaz nakon ispravke | Adna | 
| Preuzimanje i pokretanje ZIP-a na drugom računaru | Emir | 

**Pitanje za partnera.** Kojim redoslijedom trener želi kreirati klijenta, poslati aktivacijski kod i provjeriti da je nalog aktiviran?

- Povratna informacija i izvor — Product Owner je pregledao inicijalnu bazu podataka i JavaFX desktop paket te potvrdio da struktura baze i samostalno pokretanje desktop aplikacije odgovaraju specifikaciji projekta, uz napomenu da skripta za pakovanje (package-desktop.ps1) mora raditi bez ručnih izmjena i na Windows i na Linux okruženju.


- Odluka za backlog — Nema novih promjena
- Ocjena cilja — Ostvaren, uz dokaz: svih 18 tabela uspješno je kreirano putem Flyway migracije (V1__init.sql) u bazi fitness_promjena_s14, multi-module Maven build (./mvnw clean verify) prolazi bez grešaka, a jpackage generiše samostalnu desktop distribuciju sa uključenim Java runtimeom


- Završeno — 9 kartica i 18 SP.


- Otvoreno ili preneseno — bez

## 3. Retrospektiva tima

| Pitanje | Zaključak tima |
|---|---|
| Koji postupak želimo ponoviti? | Pisanje kratke tehničke dokumentacije odmah uz završeni zadatak |
| Na kojem koraku je došlo do zastoja? | pokretanju Windows-specifičnih komandi/skripti na Linux okruženju|
| Šta ćemo promijeniti već na prvom PR-u Sprinta 2? | Uvesti obaveznu provjeru u PR šablonu da svaka skripta i konfiguracija radi na oba OS-a bez hardkodiranih putanja |
| Ko provodi promjenu? | Emir |

## 4. Zaključak za S2

Planirani cilj je da trener može obaviti prijavu i odjavu, a servis odbiti operaciju korisniku bez odgovarajuće uloge. Prije planiranja potvrditi način kreiranja prvog administratora i testnu infrastrukturu. Odluke iz reviewa povezati sa stvarnim YouTrack karticama.
