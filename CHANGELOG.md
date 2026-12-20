# Pregled izmjena

## [Unreleased]

## [0.3.0] · Sprint 3

- FP-21 i FP-22 · Katalog s arhiviranjem vježbi i šabloni s redoslijedom i parametrima serija.
- FP-23 i FP-24 · Pretraga klijenata, profil i pozivi za aktivaciju. Direktna dodjela ili prilagodba kopije šablona za aktivnog klijenta.
- FP-25 i FP-26 · Pravila početka, završetka, prekida i otkazivanja. Dashboard s detaljima i historijom treninga.
- FP-27 · Obavijesti trenera o završetku i prekidu treninga uz evidenciju čitanja.
- FP-28 · Blokada s rokom ili bez njega, odblokiranje i historija. Prije pokretanja primijeniti [Flyway V2](docs/fp-28.md).
- FP-29 · Review, retrospektiva i integracijski test očuvanja dodjele do završetka treninga.
- Uklonjeni su prototip početnog ekrana i nekorišteni importi.

## [0.2.0] · Sprint 2

- FP-11–FP-13 · JDBC, HikariCP, transakcije, korisnički DAO i izolovani MySQL testovi.
- FP-14–FP-16 · Argon2id, validacija naloga, uloge, sesija, prijava i odjava trenera.
- FP-17 · Administratorsko kreiranje trenera u jednoj transakciji.
- FP-18 · Klijentski nalog, veza s trenerom i jednokratni aktivacijski kod u core modulu.
- FP-19 · Pokretanje izvoza lokalne baze uz provjeru ovlaštenja i evidenciju rezultata.
- FP-20 · Zajednički testni podaci, test cijelog toka naloga, desktop CI izvještaji i upute za izdanje.

## [0.1.0] · Sprint 1

Cilj prvog izdanja je provjeriti razvojno okruženje, automatizovanu izgradnju i distribuciju početnog desktop ekrana. Prije objave zadržati potvrđene stavke i upisati datum izdanja.

### Razvojno okruženje

- Java 25 i Maven Wrapper za zajednički build modula core, desktop i api.
- Početna Flyway migracija za MySQL i upute za pripremu razvojne baze.
- JUnit provjera dostupnosti i sadržaja početne migracije.

### Desktop i distribucija

- Početni JavaFX prozor s FXML prikazom i kontrolerom.
- GitHub Actions provjera builda i testova.
- Windows x64 paket s uključenim Java runtimeom.

### Opseg izdanja

Demonstracija pokriva pokretanje početnog prozora. Prijava korisnika i upravljanje ulogama planirani su za 0.2.0.
