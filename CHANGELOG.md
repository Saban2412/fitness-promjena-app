## [Unreleased]

### Added

- FP-19 Admin-only MySQL exports with file checks, backup history and desktop feedback.
- User account model with role and status enums.
- JDBC-based user account persistence and lookup.
- Controlled duplicate email handling.
- MySQL integration tests for user account persistence.
- Argon2id password hashing using Password4j.
- User account creation and credential verification.
- Email normalization and account input validation.
- Authenticated user identity model.
- Pending and blocked account login restrictions.
- Unit and integration tests for authentication.
- Centralized role-based access policy.
- Desktop session lifecycle management.
- Authentication and authorization exceptions.
- Protected trainer account operation.
- Current account status verification.
- Session and authorization unit tests.
- Protected service integration tests.
- JavaFX trainer login and logout interface.
- FXML-based trainer home view.
- Desktop application styling.
- Asynchronous credential verification.
- Login validation and error handling.
- Session lifecycle integration.
- Duplicate submission prevention.
- Automated desktop authentication flow tests.
- Administrator desktop authentication.
- Administrator trainer creation form.
- Transactional trainer account and profile creation.
- Development administrator initialization utility.
- Duplicate trainer email handling.
- Trainer creation authorization tests.
- Administrator desktop interaction tests.
- Create pending client accounts.
- Associate clients with authenticated trainers.
- Generate and hash activation codes.
- Validate expiration and failed attempts.
- Activate client accounts with credentials.
- Prevent activation code reuse.
- Support activation code replacement.
- Handle concurrent activation requests.

### Changed

### Fixed
- Mock User validation fix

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
