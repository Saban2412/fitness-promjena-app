# Fitness Promjena

Fitness Promjena je projekat za online saradnju trenera i klijenta. Trener priprema trening iz šablona i dodjeljuje ga klijentu. Klijent kroz mobilnu simulaciju evidentira početak i ishod treninga. Trener na desktopu prati rezultate i napredak.

## Šta demonstriramo u Sprintu 1

Cilj prvog izdanja je pokazati da drugi član tima može izgraditi projekat, pripremiti razvojnu bazu i otvoriti početni JavaFX prozor iz preuzetog paketa. Prijava i upravljanje nalozima planirani su za Sprint 2.

## Pokretanje preuzetog paketa na Windowsu x64

1. Preuzmite ZIP aplikacije iz GitHub Releasea ili iz odjeljka **Artifacts** odgovarajućeg GitHub Actions izvršavanja.
2. Raspakujte cijelu arhivu u direktorij u kojem imate pravo pisanja.
3. Otvorite direktorij koji sadrži `FitnessPromjena.exe`, `app` i `runtime`. Pokrenite izvršnu datoteku dvostrukim klikom.
4. Provjerite naslov prozora i poruku početnog ekrana. Zatvorite prozor pa ga otvorite ponovo.

Za prikaz početnog ekrana paket koristi uključeni Java runtime. Direktorije `app` i `runtime` čuvajte zajedno s izvršnom datotekom.

## Pokretanje iz izvornog koda

Potrebni su Git, JDK 25 i pristup Maven repozitorijima pri prvom pokretanju. Klonirajte repozitorij, otvorite korijenski `pom.xml` u IntelliJ IDEA i izaberite JDK 25. Komande pokrenite iz korijena repozitorija.

| Korak | Linux | Windows PowerShell |
|---|---|---|
| Provjera JDK-a i Wrappera | `./mvnw -v` | `.\mvnw.cmd -v` |
| Build i provjere svih modula | `./mvnw clean verify` | `.\mvnw.cmd clean verify` |
| Priprema desktopa i njegovih zavisnosti | `./mvnw -pl desktop -am install` | `.\mvnw.cmd -pl desktop -am install` |
| Pokretanje u grafičkom okruženju | `./mvnw -pl desktop javafx:run` | `.\mvnw.cmd -pl desktop javafx:run` |

Na Linuxu pokrenite JavaFX iz grafičke sesije s dostupnim GTK bibliotekama. Za grešku s dozvolama provjerite izvršnu dozvolu za `mvnw` u Gitu. Za grešku pri pronalasku modula `core` ponovite korak `install` na istoj grani.

## Razvojna baza

Postupak pripreme MySQL baze i Flyway migracije opisan je u [uputama za bazu](docs/database-setup.md). Početna migracija je `core/src/main/resources/db/migration/V1__init.sql`. Za ponovljivu provjeru koristite zasebnu praznu bazu s testnim podacima.

## Dokumentacija

- [Opseg proizvoda i arhitektura](docs/architecture.md)
- [Scrum, tim i pravila rada](docs/methodology.md)
- [Build, testovi i distribucija](docs/ci-cd.md)
- [Sprint 1 — Review i retrospektiva](docs/sprints/sprint-01.md)
- [Postupak objave verzije](docs/release.md)
- [Pregled izmjena](CHANGELOG.md)
