# Sprint 1 · System Design & Project Setup

**Cilj** — Drugi član može pripremiti praznu razvojnu bazu, izgraditi sva tri Java modula i pokrenuti početni JavaFX ekran iz preuzetog Windows paketa.

**Voditelj** — Emir Šabanović · **Ciljna verzija** — v0.1.0 · **Početni plan** — 9 kartica / 18 SP

**Status zapisa** — Radna verzija za S1-9. Prije spajanja zamijeniti polja u uglastim zagradama provjerenim podacima. Kada dokaz nedostaje, navesti šta je otvoreno, ko ga pribavlja i do kada.

| Podatak | Vrijednost |
|---|---|
| Period sprinta prema YouTracku | [početak – kraj] |
| Datum reviewa i retrospektive | [datum] |
| Prisutni članovi i predstavnik partnera | [stvarni učesnici] |
| YouTrack sprint i export | [link] |
| Vođenje prioriteta i Scrum događaja | [osobe i odgovornosti] |

## 1. Pregled kartica

| Plan | Nosilac | SP | Šta je poznato i koji dokaz dodati |
|---|---|---:|---|
| S1-1 · Organizacija projekta | Emir | 1 | Prijavljeno Done. [kartica i primjer povezanog PR-a] |
| S1-2 · Potvrda MVP-a | Emir | 2 | Prijavljeno Done. [potvrđeni tok i odgovori o danima, coaching statusu i mjerama] |
| S1-3 · Arhitektura | Emir | 2 | Prijavljeno Done. [link na odobrene dijagrame] |
| S1-4 · MySQL i Flyway | Delila | 2 | Prijavljen uspješan prolaz. [status, PR i validacija na praznoj bazi] |
| S1-5 · Maven i Java 25 | Emir | 3 | Prijavljen uspješan prolaz. [status, PR i rezultat iz svježeg klona] |
| S1-6 · JavaFX | Azra | 2 | [status, PR i rezultat pokretanja iz paketa S1-8] |
| S1-7 · CI i JUnit | Adna | 3 | Lokalni clean test je prošao. [status, PR, neuspješan i ispravljeni Actions run] |
| S1-8 · Distribucija | Adna | 2 | [status, PR, Windows artefakt i rezultat nezavisnog pokretanja] |
| S1-9 · Review i retrospektiva | Emir | 1 | [odluka reviewa i dogovorena promjena za S2] |

## 2. Sprint Review

**Dostupni lokalni rezultat.** U ispisu komande `./mvnw clean test` za `0.1.0-SNAPSHOT` Maven je prijavio BUILD SUCCESS. Klasa `ba.fitnesspromjena.core.DatabaseMigrationResourceTest` izvršila je 2 testa, uz 0 neuspjeha, 0 grešaka i 0 preskočenih. Za CI i distribuciju evidentirati njihove zasebne rezultate.

| Demonstracija | Ko pokazuje | Zapažanje ili link |
|---|---|---|
| Veza YouTrack kartica → commit → PR | Emir | [primjer] |
| Prazna baza → V1 → validate → ponovljeni migrate | Delila | [ishod i broj tabela] |
| Početni JavaFX ekran i FXML poruka | Azra | [ishod] |
| Pad JUnit testa i prolaz nakon ispravke | Adna | [oba runa] |
| Preuzimanje i pokretanje ZIP-a na drugom računaru | Član koji provjerava paket | [ime, OS, SHA, ishod] |

**Pitanje za partnera.** Kojim redoslijedom trener želi kreirati klijenta, poslati aktivacijski kod i provjeriti da je nalog aktiviran?

- Povratna informacija i izvor — [sažetak ili navesti da odgovor još nije primljen]
- Odluka za backlog — [promjena, kartica i obrazloženje]
- Ocjena cilja — [ostvaren / djelimično ostvaren / nije ostvaren, uz dokaz]
- Završeno — [broj kartica] i [zbir SP]. Promjene početnog opsega — [zapis].
- Otvoreno ili preneseno — [kartica, razlog, preostali rad i nova odluka o prioritetu]

## 3. Retrospektiva tima

| Pitanje | Zaključak tima |
|---|---|
| Koji postupak želimo ponoviti? | [konkretan primjer] |
| Na kojem koraku je došlo do zastoja? | [uzrok i uticaj] |
| Šta ćemo promijeniti već na prvom PR-u Sprinta 2? | [jedna provjerljiva promjena] |
| Ko provodi promjenu i kada provjeravamo rezultat? | [ime, rok i kriterij] |

Prijedlog za raspravu — uz svaki PR u S2 navesti komandu za lokalnu provjeru i očekivani ishod. Na sljedećoj retrospektivi provjeriti je li drugi član mogao ponoviti postupak bez dodatnih uputa.

## 4. Zaključak za S2

Planirani cilj je da trener može obaviti prijavu i odjavu, a servis odbiti operaciju korisniku bez odgovarajuće uloge. Prije planiranja potvrditi način kreiranja prvog administratora i testnu infrastrukturu. Odluke iz reviewa povezati sa stvarnim YouTrack karticama.

Završni SHA, link na objavljeni paket i konačan zbir nakon zatvaranja S1-9 dodati u komentar kartice S1-9.
