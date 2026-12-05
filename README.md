# Fitness Promjena

Fitness Promjena je projekat za online saradnju trenera i klijenta. Trener priprema trening iz šablona i dodjeljuje ga klijentu. Klijent kroz mobilnu simulaciju evidentira početak i ishod treninga. Trener na desktopu prati rezultate i napredak.

## Sprint 2 · v0.2.0

Desktop podržava prijavu i odjavu administratora i trenera. Administrator kreira trenera i može izvesti lokalnu MySQL bazu. Core podržava kreiranje i aktivaciju klijenata. Klijentski interfejs, treninzi i mobilna simulacija su planirane funkcije.

Prije prijave pripremite [lokalnu bazu](docs/database-setup.md), aktivan testni nalog i varijable `FP_DB_URL`, `FP_DB_USERNAME`, `FP_DB_PASSWORD` u okruženju procesa koji pokreće aplikaciju. Za backup slijedite [FP-19](docs/fp-19.md). Paket ne uključuje MySQL server ni mysqldump. Za integracijske testove potreban je Docker.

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

- [Sprint 2 · review i retrospektiva](docs/sprints/sprint-02.md)
- [Objava v0.2.0](docs/release-0.2.0.md)
- [Opseg proizvoda i arhitektura](docs/architecture.md)
- [Scrum, tim i pravila rada](docs/methodology.md)
- [Build, testovi i distribucija](docs/ci-cd.md)
- [Sprint 1 — Review i retrospektiva](docs/sprints/sprint-01.md)
- [Postupak objave v0.1.0](docs/release.md)
- [Pregled izmjena](CHANGELOG.md)
