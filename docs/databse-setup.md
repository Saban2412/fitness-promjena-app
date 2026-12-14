# Postavka i verifikacija razvojne baze podataka (FP-5)

Ovaj dokument opisuje postupak kreiranja prazne razvojne MySQL baze i pokretanja početne Flyway migracije (`V1__init.sql`).

## 1. Korištene verzije alata
* **MySQL Server:** 8.0.x *(zamijeni tačnom verzijom iz `SELECT VERSION();`, npr. 8.0.40)*
* **Flyway CLI:** 10.20.0 (Redgate Community Edition)
* **JDBC Driver:** MySQL Connector/J (`mysql-connector-j-x.x.x.jar` — uključen u `drivers/` direktorij Flyway CLI instalacije)
* **Migracijska skripta:** `core/src/main/resources/db/migration/V1__init.sql`

> **Napomena:** Flyway izvršava isključivo `core/src/main/resources/db/migration/V1__init.sql`. Nemojte ručno pokretati `schema.sql` prije Flyway migracije kako bi se ispravno testirao prelazak iz potpuno prazne baze.

---

## 2. Priprema prazne razvojne baze

Povežite se na lokalni MySQL server kao administratorski korisnik (`root` ili korisnik s pravom kreiranja baza i korisnika) i izvršite sljedeće naredbe:

```sql
CREATE DATABASE fitness_promjena_s14
    CHARACTER SET utf8mb4;

CREATE USER IF NOT EXISTS 'fitness_dev'@'localhost' IDENTIFIED BY '<LOZINKA>';
GRANT ALL PRIVILEGES ON fitness_promjena_s14.* TO 'fitness_dev'@'localhost';
FLUSH PRIVILEGES;

USE fitness_promjena_s14;
SELECT DATABASE(), VERSION();
SHOW TABLES;
```

### Očekivani rezultat prije migracije:

- DATABASE() vraća fitness_promjena_s14
- VERSION() vraća MySQL 8.0.16 ili novije (neophodno za podršku CHECK ograničenja)
- SHOW TABLES; vraća prazan rezultat (Empty set)

## 3. Pokretanje Flyway migracije

Pozicionirajte se u korijen repozitorija i postavite varijable okruženja.

(Parametri allowPublicKeyRetrieval=true&useSSL=false su potrebni pri lokalnom povezivanju na MySQL 8.0+ bez SSL certifikata kako bi se izbjegla greška RSA public key is not available client side).

#### Bash

```bash
export FLYWAY_URL="jdbc:mysql://localhost:3306/fitness_promjena_s14?allowPublicKeyRetrieval=true&useSSL=false"
export FLYWAY_USER="fitness_dev"
export FLYWAY_LOCATIONS="filesystem:core/src/main/resources/db/migration"
```

#### PowerShell

```PowerShell
$env:FLYWAY_URL = "jdbc:mysql://localhost:3306/fitness_promjena_s14?allowPublicKeyRetrieval=true&useSSL=false"
$env:FLYWAY_USER = "fitness_dev"
$env:FLYWAY_LOCATIONS = "filesystem:core/src/main/resources/db/migration"
```

Zatim pokrenite niz Flyway komandi (kada zatraži lozinku, unesite lozinku lokalnog korisnika):

```Bash
flyway info
flyway migrate
flyway validate
flyway info
flyway migrate
```

### Očekivani rezultat:

Prvi flyway info prikazuje migraciju 1 - init u stanju Pending.

Prvi flyway migrate kreira flyway_schema_history i primjenjuje verziju v1 (Successfully applied 1 migration). (MySQL može prikazati upozorenje Error Code: 1681 za zastarjelu širinu prikaza cijelih brojeva, što ne utiče na kreiranje tabela).

flyway validate potvrđuje da je 1 migracija uspješno validirana (Successfully validated 1 migration).

Drugi flyway info prikazuje status Success.

Drugi flyway migrate potvrđuje idempotentnost porukom Schema fitness_promjena_s14 is up to date. No migration necessary.

## 4. Verifikacija strukture i ograničenja u bazi

Nakon migracije, u MySQL konzoli provjerite historiju, broj tabela i poslovna ograničenja:

```sql
USE fitness_promjena_s14;

SELECT version, description, script, checksum, success
FROM flyway_schema_history
ORDER BY installed_rank;

SELECT COUNT(*) AS broj_aplikacijskih_tabela
FROM information_schema.tables
WHERE table_schema = DATABASE()
  AND table_type = 'BASE TABLE'
  AND table_name <> 'flyway_schema_history';

SHOW CREATE TABLE clients;
SHOW CREATE TABLE workouts;
SHOW CREATE TABLE nutrition_plans;
```

### Očekivani rezultat:

flyway_schema_history sadrži jedan zapis za V1__init.sql sa success = 1.

broj_aplikacijskih_tabela iznosi tačno 18 (tabela users je prazna jer se prvi administrator kreira naknadno kroz aplikacijski seed).

## Database Connection Infrastructure

The application uses JDBC and HikariCP for MySQL
database connectivity and connection pooling.

### Required environment variables

| Variable | Description |
|---|---|
| FP_DB_URL | JDBC connection URL |
| FP_DB_USERNAME | Database username |
| FP_DB_PASSWORD | Database password |

### Connection pool configuration

- Maximum pool size: 5
- Minimum idle connections: 1
- Connection timeout: 10 seconds
- Validation timeout: 5 seconds

### Transaction management

The TransactionManager class manages database
transactions using a shared JDBC connection.

Successful operations are committed.
Failed operations are rolled back.

### Integration tests

Integration tests use a separate test database
configured through FP_TEST_DB_URL,
FP_TEST_DB_USERNAME and FP_TEST_DB_PASSWORD.

Run the transaction integration tests using:

./mvnw -pl core -Dtest=TransactionManagerIT test

## Integracijsko testiranje

Za integracijsko testiranje koristi se Testcontainers
biblioteka koja automatski pokreće izolovanu MySQL
instancu unutar Docker containera.

Prije početka testiranja Flyway automatski primjenjuje
sve dostupne migracije iz direktorija db/migration.

### Preduslovi

- JDK 25
- Maven Wrapper
- Pokrenut Docker Engine ili Docker Desktop

### Pokretanje unit testova

./mvnw clean test

### Pokretanje svih testova

./mvnw clean verify

### Pokretanje testova transakcija

./mvnw -pl core -Dit.test=TransactionManagerIT verify

Testna baza se automatski kreira tokom izvršavanja
integracijskih testova. Nakon završetka testne klase
zatvara se HikariCP pool i zaustavlja MySQL container.

Testne konekcije koriste parametre koje generiše
Testcontainers.