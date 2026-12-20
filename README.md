# Fitness Promjena

## v0.3.0 · Vježbe i treninzi

Fitness Promjena je JavaFX aplikacija za rad trenera s klijentima. Administrator kreira trenere i može izvesti lokalnu bazu. Trener upravlja klijentima i vježbama, priprema šablone, dodjeljuje treninge i prati rezultate.

1. U pregledu klijenata pronađite vlastitog aktivnog klijenta. Novom klijentu trener izdaje poziv za aktivaciju.
2. U Dodjeli treninga unesite naziv i termin, dodajte vježbe ili izaberite **Učitaj šablon**. Prilagodite serije, ponavljanja, težine i odmore. Kasnije izmjene šablona ne mijenjaju dodijeljeni trening.
3. Na dashboardu pratite statuse i historiju. Trener može otkazati dodijeljeni trening, pregledati obavijesti te ograničiti pristup do zadanog roka ili ručnog odblokiranja.

Klijentska aktivacija i izvršavanje treninga postoje u modulu `core`. REST API i mobilni ekran planirani su za Sprint 4.

Prije prijave pripremite [lokalnu bazu](docs/database-setup.md), aktivan testni nalog i varijable `FP_DB_URL`, `FP_DB_USERNAME`, `FP_DB_PASSWORD` u okruženju procesa koji pokreće aplikaciju. Za backup slijedite [FP-19](docs/fp-19.md). Paket ne uključuje MySQL server ni mysqldump. Za integracijske testove potreban je Docker.

## Pokretanje preuzetog paketa na Windowsu x64

1. Preuzmite ZIP aplikacije iz GitHub Releasea ili iz odjeljka **Artifacts** odgovarajućeg GitHub Actions izvršavanja.
2. Raspakujte cijelu arhivu u direktorij u kojem imate pravo pisanja.
3. Otvorite direktorij koji sadrži `FitnessPromjena.exe`, `app` i `runtime`. Pokrenite izvršnu datoteku dvostrukim klikom.
4. Provjerite prikaz prijave, prijavite se kao testni trener i odjavite se. Zatvorite prozor pa ga otvorite ponovo.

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

Postupak pripreme MySQL baze i Flyway migracije opisan je u [uputama za bazu](docs/database-setup.md). Za v0.3.0 potrebne su V1 i V2. Prije nadogradnje postojeće V1 baze napravite sigurnosnu kopiju i slijedite [FP-28](docs/fp-28.md). Za ponovljivu provjeru koristite zasebnu praznu bazu s testnim podacima.

## Dokumentacija

- [Objava v0.3.0](docs/release-0.3.0.md) i [zapisnik Sprinta 3](docs/sprints/sprint-03.md)
- [Katalog](docs/fp-21.md), [šabloni](docs/fp-22.md), [klijenti](docs/fp-23.md) i [dodjela](docs/fp-24.md)
- [Statusi](docs/fp-25.md), [dashboard](docs/fp-26.md), [obavijesti](docs/fp-27.md) i [blokade](docs/fp-28.md)

- [Sprint 2 · review i retrospektiva](docs/sprints/sprint-02.md)
- [Objava v0.2.0](docs/release-0.2.0.md)
- [Opseg proizvoda i arhitektura](docs/architecture.md)
- [Scrum, tim i pravila rada](docs/methodology.md)
- [Build, testovi i distribucija](docs/ci-cd.md)
- [Sprint 1 — Review i retrospektiva](docs/sprints/sprint-01.md)
- [Postupak objave v0.1.0](docs/release.md)
- [Pregled izmjena](CHANGELOG.md)
