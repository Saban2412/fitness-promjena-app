# Opseg i arhitektura

## Korisnici i cilj proizvoda

Partneru Fitness Promjena potreban je zajednički pregled planiranih i izvršenih treninga. Glavni scenario počinje kada trener odabere klijenta i šablon. Nakon dodjele klijent preuzima svoj trening i evidentira rezultat. Trener pregledava ishod i prema rezultatima priprema naredni trening.

| Uloga | Planirane radnje | Primjer pravila pristupa |
|---|---|---|
| Administrator | Kreiranje trenerskog naloga, pokretanje backupa | Pokretanje backupa zahtijeva administratorsku ulogu. |
| Trener | Vježbe, šabloni, dodjele, mjerenja, planovi ishrane i izvještaji | Dodjela je dozvoljena za klijenta povezanog s tim trenerom. |
| Klijent | Aktivacija naloga, upitnik, izvršavanje treninga i unos mjerenja | Pristup podacima ograničen je na vlastiti nalog. |

## Granice modula

Roditeljski Maven projekat okuplja tri Java modula. Sprint 1 postavlja strukturu. Sljedeći sprintovi uvode ponašanje opisano ispod.

| Dio | Odgovornost |
|---|---|
| `desktop` | JavaFX i FXML prikazi za trenera i administratora. Kontroleri obrađuju korisnički unos i pozivaju servise. |
| `core` | Modeli, servisi, pravila pristupa, transakcije i DAO sloj. Čuva zajednička pravila za desktop i API. |
| `api` | REST autentifikacija i obrada zahtjeva mobilnog klijenta. Iz provjerenog identiteta dobija korisnika za poziv servisa. |
| Mobilna simulacija | Pristupa podacima preko API-ja. Planirana u Sprintu 4. |
| MySQL | Čuva poslovne podatke. Flyway evidentira primijenjene verzije sheme. |

```mermaid
flowchart TD
    A["JavaFX i FXML"] --> B["Desktop kontroleri"]
    C["Mobilna simulacija"] --> D["REST API"]
    B --> E["Core servisi i pravila pristupa"]
    D --> E
    E --> F["DAO i JDBC"]
    F --> G[("MySQL")]
```

## Odluke koje utiču na implementaciju

- **Dodjela treninga.** Kopiraju se vježbe, redoslijed, odmori i serije u zasebnu dodjelu. Ako trener kasnije promijeni šablon, prethodni trening zadržava originalni sadržaj. Sve stavke jedne dodjele treba upisati u istoj transakciji.
- **Vlasništvo.** Složeni strani ključ u `workouts` provjerava par klijent–trener. Servis dodatno provjerava identitet prijavljenog korisnika. Pri izradi šablona servis provjerava pripadnost vježbi treneru.
- **Statusi.** Početna shema dozvoljava ASSIGNED, IN_PROGRESS, COMPLETED, STOPPED, SKIPPED, MISSED i CANCELLED. Tim u S3-5 dokumentuje za svaku radnju ko je smije izvršiti i iz kojeg stanja.
- **Podaci o zdravlju.** Odgovori se čuvaju odvojeno od općeg upitnika. U logove, obavijesti i demonstracijske snimke ne unositi stvarne zdravstvene podatke.
- **Početni administrator.** V1 predviđa kreiranje prvog administratora kroz aplikacijski seed. Postupak i provjeru ponovnog pokretanja razraditi u Sprintu 2.
- **Planovi ishrane.** Baza čuva putanju do PDF-a. Pri provjeri oporavka sistema posebno provjeriti i dostupnost samih datoteka.

## Pregled dijagrama

Uz svaku reviziju usporediti ER s migracijama, use case s korisničkim tokovima i UML sa stvarnim klasama. Za S1-3 evidentirati odobrenu reviziju dijagrama u zapisniku sprinta. Gornji prikaz opisuje zavisnosti modula.
