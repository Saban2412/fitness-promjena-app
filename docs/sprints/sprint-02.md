# Sprint 2 · Core & Auth · FP-20

Radni zapisnik za review i retrospektivu. Emir Šabanović vodi zapis. Plan je 10 kartica i 32 SP za v0.2.0. Cilj je demonstrirati prijavu i prava korisnika, rad s nalozima i sigurnosnu kopiju lokalne testne baze.

- Datum, učesnici i osoba koja daje povratnu informaciju — dopuniti na sastanku.
- Demonstrirani commit, GitHub Actions i YouTrack sprint — upisati stvarne poveznice.
- Odluka o prihvatanju cilja i obrazloženje — upisati nakon demonstracije.

## Review po karticama

U zadnju kolonu unijeti Done i dokaz, ili preneseno, razlog, vlasnika i sljedeći sprint. Status potvrditi u YouTracku. Broj bodova pripada cijeloj prihvaćenoj kartici.

| Kartica | Nosilac po planu | SP | Šta pokazati | Ishod i dokaz |
|---|---|---:|---|---|
| FP-11 | Delila | 3 | TransactionManagerIT potvrđuje commit i rollback | provjeriti |
| FP-12 | Adna | 3 | Testcontainers pokreće MySQL, Flyway primjenjuje V1 | provjeriti |
| FP-13 | Emir | 3 | JdbcUserDaoIT čita korisnika i obrađuje duplikat | provjeriti |
| FP-14 | Emir | 3 | AccountServiceIT odbija pogrešnu lozinku i blokiran nalog | provjeriti |
| FP-15 | Emir | 3 | AccessPolicyTest i SessionContextTest provjeravaju prava i prekid sesije | provjeriti |
| FP-16 | Azra | 5 | Prijava, ime trenera i odjava na desktopu | provjeriti |
| FP-17 | Azra | 3 | Administrator kreira trenera, duplikat e-maila se odbija | provjeriti |
| FP-18 | Delila | 5 | Aktivacija, odbijanje pogrešnog i iskorištenog koda | provjeriti |
| FP-19 | Adna | 3 | Admin izvozi bazu, provjera evidencije i lokacije kopije za S5-3 | provjeriti |
| FP-20 | Emir | 1 | Zapisnik, feedback i dogovorena promjena za S3 | otvoreno do prihvatanja |

Završeno ___ kartica / ___ SP. Preneseno ___ kartica / ___ SP. Promjena opsega i razlog ___.
Ako je FP-11–FP-19 prihvaćeno, zbir iznosi 31 SP. Sa FP-20 ukupan zbir iznosi 32 SP.

## Redoslijed demonstracije

1. Azra otvara desktop. Pokazuje neuspjelu prijavu, uspješnu prijavu administratora, kreiranje testnog trenera i odbijanje duplikata. Odjavljuje administratora.
2. Trener se prijavljuje svojim novim podacima i vidi vlastito ime. Nema administrativnih akcija. Nakon odjave vraća se prijava. Emir pokazuje test direktnog odbijanja pristupa kroz AccessPolicy i BackupServiceIT.
3. Delila u IntelliJ pokreće AccountLifecycleIT. Pokazuje ID trenera, ID klijenta i uloge. U ClientServiceIT pokazuje PENDING prije aktivacije, ACTIVE i used_at poslije, pogrešan kod, istekao kod i samo jednog pobjednika pri paralelnom pokušaju. Ovo je demonstracija core logike. Mobilni ekran i potvrda e-maila ostaju za kasniji sprint.
4. Adna ponovo prijavljuje administratora i bira Backup baze. Poredi naziv i broj bajtova s tabelom backups. Privatno čuva SQL i kontrolni zbir za S5-3. Za review pokazati redigovan dokaz.
5. Emir prikazuje Surefire i Failsafe rezultate istog commita. Za svaki scenario zapisati šta je tim vidio, odstupanje i odluku. Ne prikazivati lozinke, kodove, podatke klijenata ili puni SQL.

## Povratne informacije

Pitati osobu koja je pratila demo šta je bilo nejasno kod prijave, kome treba dozvoliti ponovno izdavanje koda i šta treba vidjeti poslije backupa. Prikupiti stvarne odgovore. Ako partner nije prisutan, označiti da je povratna informacija interna.

| Izvor i datum | Opažanje | Prihvaćeno, odgođeno ili odbijeno i razlog | Kartica i vlasnik |
|---|---|---|---|
| dopuniti | dopuniti | dopuniti | dopuniti |

## Retrospektiva

- Šta je funkcionisalo — upisati konkretan primjer iz tima.
- Šta nas je usporilo — razmotriti prelazak na Windows, ponovnu konfiguraciju MySQL-a i neusklađene testne upute.
- Prijedlog jedne promjene za Sprint 3 — Adna Đulan u prvom PR-u S3 provjerava pokretanje na drugom računaru prema README-u. Emir prije spajanja provjerava priloženi rezultat. Uspjeh znači da drugi član može pokrenuti testove i otvoriti prijavu slijedeći samo pisane upute.
- Odluka tima, potvrđeni nosilac i rok — dopuniti nakon dogovora.

Zapis zaključiti prije odobrenja FP-20. Nakon objave u YouTrack dodati link na izdanje i stvarni SHA.
