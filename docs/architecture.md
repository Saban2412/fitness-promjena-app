# Opseg i arhitektura

## Korisnici i cilj proizvoda

Partneru Fitness Promjena potreban je zajednički pregled planiranih i izvršenih treninga. Glavni scenario počinje kada trener odabere aktivnog klijenta i sastavi trening direktno ili iz šablona. Nakon dodjele klijent preuzima svoj trening i evidentira rezultat. Trener pregledava ishod i prema rezultatima priprema naredni trening.

| Uloga | Planirane radnje | Primjer pravila pristupa |
|---|---|---|
| Administrator | Kreiranje trenerskog naloga, pokretanje backupa | Pokretanje backupa zahtijeva administratorsku ulogu. |
| Trener | Vježbe, šabloni, dodjele, mjerenja, planovi ishrane i izvještaji | Dodjela je dozvoljena za klijenta povezanog s tim trenerom. |
| Klijent | Aktivacija naloga, upitnik, izvršavanje treninga i unos mjerenja | Pristup podacima ograničen je na vlastiti nalog. |

## Granice modula

Roditeljski Maven projekat okuplja tri Java modula. U v0.3.0 desktop poziva core direktno. Isprekidane veze prikazuju plan za Sprint 4.

| Dio | Odgovornost |
|---|---|
| `desktop` | JavaFX i FXML prikazi za trenera i administratora. Kontroleri obrađuju korisnički unos i pozivaju servise. |
| `core` | Modeli, servisi, pravila pristupa, transakcije i DAO sloj. Čuva zajednička pravila za desktop i API. |
| `api` | Planirana REST autentifikacija i obrada zahtjeva mobilnog klijenta. Iz provjerenog identiteta dobija korisnika za poziv servisa. |
| Mobilna simulacija | Pristupa podacima preko API-ja. Planirana u Sprintu 4. |
| MySQL | Čuva poslovne podatke. Flyway evidentira primijenjene verzije sheme. |

```mermaid
flowchart TD
    A["JavaFX i FXML"] --> B["Desktop kontroleri"]
    C["Mobilna simulacija"] -.-> D["REST API"]
    B --> E["Core servisi i pravila pristupa"]
    D -.-> E
    E --> F["DAO i JDBC"]
    F --> G[("MySQL")]
```

## Odluke koje utiču na implementaciju

- **Dodjela treninga.** Kopiraju se vježbe, redoslijed, odmori i serije u zasebnu dodjelu. Ako trener kasnije promijeni šablon, prethodni trening zadržava originalni sadržaj. Sve stavke jedne dodjele treba upisati u istoj transakciji.
- **Vlasništvo.** Složeni strani ključ u `workouts` provjerava par klijent–trener. Servis dodatno provjerava identitet prijavljenog korisnika. Pri izradi šablona servis provjerava pripadnost vježbi treneru.
- **Statusi.** Početna shema dozvoljava ASSIGNED, IN_PROGRESS, COMPLETED, STOPPED, SKIPPED, MISSED i CANCELLED. Dostupni prijelazi opisani su u [FP-25](fp-25.md). V2 dodaje client_blocks i vezu stopped_by_block_id za sistemski prekid. [FP-27](fp-27.md) opisuje transakcijski upis obavijesti.
- **Podaci o zdravlju.** Odgovori se čuvaju odvojeno od općeg upitnika. U logove, obavijesti i demonstracijske snimke ne unositi stvarne zdravstvene podatke.
- **Početni administrator.** V1 predviđa kreiranje prvog administratora kroz aplikacijski seed. LocalAdminSeed je namijenjen samo lokalnoj razvojnoj bazi.
- **Planovi ishrane.** Baza čuva putanju do PDF-a. Pri provjeri oporavka sistema posebno provjeriti i dostupnost samih datoteka.

## Pregled dijagrama

Uz svaku reviziju usporediti ER s migracijama, use case s korisničkim tokovima i UML sa stvarnim klasama. Za S1-3 evidentirati odobrenu reviziju dijagrama u zapisniku sprinta. Gornji prikaz opisuje zavisnosti modula.

## DAO sloj i pristup korisničkim nalozima

Modul `core` koristi DAO (Data Access Object) obrazac za pristup
relacionoj bazi podataka.

Interfejs `UserDao` definiše operacije upisa, pronalaska korisnika
prema identifikatoru i e-mail adresi te ažuriranja osnovnih podataka
profila.

Klasa `JdbcUserDao` implementira navedene operacije koristeći JDBC
i parametrizovane SQL upite.

### Upravljanje transakcijama

DAO metode primaju postojeći `Connection` objekat.

Upravljanje transakcijama pripada komponenti `TransactionManager`.
DAO metode ne izvršavaju commit ili rollback i ne zatvaraju
konekciju koju su primile od pozivaoca.

PreparedStatement i ResultSet objekti zatvaraju se korištenjem
try-with-resources konstrukcije.

### Korisnički nalozi

Model `User` predstavlja zapis iz tabele `users`.

Podržane uloge su ADMIN, TRAINER i CLIENT.
Podržani statusi su PENDING, ACTIVE i BLOCKED.

Korisnički nalog u statusu PENDING može postojati bez
e-mail adrese i pristupnih podataka do završetka aktivacije.

### Jedinstvenost e-mail adrese

Jedinstvenost e-mail adrese osigurana je ograničenjem
`uq_users_email` u bazi podataka.

JdbcUserDao prepoznaje kršenje ovog ograničenja i prijavljuje
DuplicateEmailException.

### Testiranje

Integracijski testovi JdbcUserDaoIT koriste izolovanu MySQL bazu
pokrenutu putem Testcontainers infrastrukture.

Testovi obuhvataju upis i učitavanje korisnika, mapiranje uloga,
kontrolu duplikata, ažuriranje profila i ponašanje DAO sloja
unutar transakcije.

## Autentifikacija korisnika

Modul core sadrži AccountService koji upravlja kreiranjem
korisničkih naloga i provjerom pristupnih podataka.

Servis koristi UserDao za pristup korisničkim podacima i
TransactionManager za upravljanje transakcijama.

### Čuvanje lozinki

Lozinke se obrađuju pomoću Argon2id algoritma i Password4j
biblioteke.

Konfiguracija algoritma uključuje 19456 KiB memorije,
dvije iteracije, jedan stepen paralelizma i izlaz od 32 bajta.

Svako hashiranje koristi nasumično generisanu sol.

U tabelu users upisuje se kodirani hash lozinke.

### Kreiranje naloga

Prije upisa korisnika servis normalizuje e-mail adresu,
provjerava ulazne podatke i hashira lozinku.

Jedinstvenost e-mail adrese osigurana je ograničenjem
uq_users_email u MySQL bazi.

### Provjera pristupnih podataka

Uspješna autentifikacija vraća AuthenticatedUser objekat
koji sadrži identifikator korisnika i njegovu ulogu.

Neispravni pristupni podaci, neaktivni nalozi i aktivne
blokade rezultiraju odbijenom prijavom.

Privremena blokada prestaje važiti istekom vremena
definisanog kolonom blocked_until.

### Testiranje

PasswordHasherTest provjerava hashiranje i ispravnost
provjere lozinki.

AccountServiceIT pokriva kreiranje naloga, autentifikaciju,
duplikate e-mail adresa, statuse korisnika i transakcijski
rollback.

## Sesija i kontrola pristupa

Desktop aplikacija koristi SessionContext za čuvanje
identiteta trenutno prijavljenog korisnika u memoriji.

Jedna instanca SessionContext dijeli se između JavaFX
kontrolera tokom životnog ciklusa desktop aplikacije.

Nakon uspješne autentifikacije u sesiju se sprema
AuthenticatedUser objekat koji sadrži identifikator
korisnika i njegovu ulogu.

Odjavom korisnika trenutno sačuvani identitet se uklanja.

### AccessPolicy

Modul core sadrži AccessPolicy komponentu koja definiše
pravila pristupa zaštićenim operacijama.

Svaka zaštićena servisna operacija prima AuthenticatedUser
i provjerava odgovarajuće ovlaštenje prije izvršavanja.

Podržane operacije u Sprintu 2 uključuju:

- VIEW_TRAINER_HOME
- CREATE_TRAINER
- CREATE_CLIENT
- RUN_BACKUP

Neprijavljeni korisnik dobija
AuthenticationRequiredException.

Korisnik bez odgovarajućeg ovlaštenja dobija
AccessDeniedException.

### Provjera trenutnog stanja naloga

Zaštićena operacija čitanja imena prijavljenog trenera
provjerava trenutnu ulogu i status korisnika u bazi.

Podaci o korisniku dohvaćaju se korištenjem identifikatora
iz autentifikovanog identiteta.

Operacije nad podacima drugih korisnika zahtijevaju
dodatnu provjeru vlasništva ili povezanosti korisnika.

### Granice modula

SessionContext pripada desktop modulu.

AuthenticatedUser i AccessPolicy pripadaju core modulu.

Budući REST API koristiće identitet dobijen provjerom
pristupnog tokena za pozivanje istih poslovnih servisa.

## JavaFX autentifikacija i desktop navigacija

Desktop modul koristi JavaFX, FXML i CSS za implementaciju
korisničkog interfejsa.

TrainerController povezuje FXML elemente s korisničkim
akcijama, dok LoginFlow koordinira autentifikaciju,
provjeru pristupa i upravljanje sesijom.

### Asinhrono izvršavanje

Operacije autentifikacije koje uključuju MySQL pristup
i Argon2id provjeru izvršavaju se na pozadinskoj niti.

Promjene korisničkog interfejsa i sesije izvršavaju se
na JavaFX Application Threadu.

Tokom prijave onemogućeno je višestruko slanje zahtjeva.

### Životni ciklus sesije

Nakon uspješne autentifikacije i provjere uloge trenera ili administratora
pokreće se SessionContext.

Odjavom se brišu prethodni identitet i prikazani
korisnički podaci.

Zakašnjeli rezultati prethodnih pokušaja prijave
zanemaruju se nakon odjave ili zatvaranja aplikacije.

## Administratorsko kreiranje trenerskih naloga

Administrator koristi desktop aplikaciju za kreiranje
novih trenerskih naloga.

Nakon uspješne autentifikacije aplikacija određuje
odgovarajući prikaz na osnovu korisničke uloge.

TrainerService upravlja kreiranjem trenerskog naloga.

### Autorizacija

Operacija zahtijeva CREATE_TRAINER ovlaštenje.

Prije upisa podataka provjeravaju se trenutna uloga
i status administratora u bazi podataka.

### Transakcijsko kreiranje naloga

Kreiranje korisnika i trenerskog profila izvršava se
u okviru jedne JDBC transakcije.

Prvi upis kreira zapis u tabeli users.

Drugi upis kreira povezani zapis u tabeli trainers.

U slučaju greške TransactionManager poništava
neuspješnu transakciju.

### Upravljanje lozinkama

Validacija i hashiranje lozinke koriste postojeću
AccountService i PasswordHasher implementaciju.

Jedinstvenost e-mail adrese garantuje uq_users_email.

### Desktop interfejs

Administrator može kreirati trenerski nalog kroz
JavaFX formu.

Operacija se izvršava u pozadinskoj niti.

Nakon uspješnog kreiranja administrator ostaje
prijavljen i može nastaviti s radom.