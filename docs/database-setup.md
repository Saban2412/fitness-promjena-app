# Postavka i verifikacija razvojne baze podataka (FP-5)

Ovaj dokument opisuje postupak kreiranja prazne razvojne MySQL baze i pokretanja Flyway migracija V1 i V2.

## 1. Korištene verzije alata
* **MySQL Server:** 8.0.x (lokalni primjer 8.0.46)
* **Flyway CLI:** 10.20.0 (Redgate Community Edition)
* **JDBC Driver:** MySQL Connector/J (`mysql-connector-j-x.x.x.jar` — uključen u `drivers/` direktorij Flyway CLI instalacije)
* Migracije su u `core/src/main/resources/db/migration`.

> **Napomena:** Flyway izvršava verzionisane skripte po redoslijedu. Upute za postojeću V1 bazu su u [FP-28](fp-28.md). Nemojte ručno pokretati `schema.sql` prije Flyway migracije kako bi se ispravno testirao prelazak iz potpuno prazne baze.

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

Na praznoj bazi Flyway primjenjuje V1 i V2. Na bazi s uspješno primijenjenim V1 očekuje se samo V2 kao Pending. Nakon migracije provjeri da validate prolazi i da su obje verzije označene kao Success. Naredni migrate ne treba primijeniti nove promjene.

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

flyway_schema_history sadrži zapise za V1 i V2 sa success = 1.

broj_aplikacijskih_tabela iznosi 19 uključujući client_blocks na čistoj instalaciji V2.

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

## Testovi od Sprinta 2

Pokreni Docker Desktop sa Linux kontejnerima. Testcontainers kreira izolovanu MySQL instancu, a Flyway primjenjuje migracije. MySqlIntegrationTest postavlja HikariCP i TransactionManager. Podaci iz FP_DB_* pripadaju aplikaciji. Integracijske testove pokreći bez ručnog kreiranja testne baze i bez FP_TEST_DB_* postavki.

| Opseg | Windows PowerShell | Linux |
|---|---|---|
| Unit | `.\mvnw.cmd clean test` | `./mvnw clean test` |
| Transakcije | `.\mvnw.cmd -pl core "-Dit.test=TransactionManagerIT" verify` | `./mvnw -pl core -Dit.test=TransactionManagerIT verify` |
| Svi moduli i integracije | `.\mvnw.cmd clean verify` | `./mvnw clean verify` |

Za administratorski izvoz pročitaj [FP-19](fp-19.md). Koristi isključivo testne podatke za demonstraciju.
