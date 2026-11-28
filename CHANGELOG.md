## [Unreleased]

### Added

- User account model with role and status enums.
- JDBC-based user account persistence and lookup.
- Controlled duplicate email handling.
- MySQL integration tests for user account persistence.

### Changed

### Fixed

# Pregled izmjena

## U pripremi · 0.1.0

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
