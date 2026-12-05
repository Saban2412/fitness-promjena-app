# Pregled izmjena

## [Unreleased]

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
