# Kontinuirana integracija i isporuka

Ovaj vodič prati dogovoreni postupak za Sprint 1. Pri pregledu verzije izvor za nazive jobova, okidače i putanje je `.github/workflows/ci.yml`. Za postupak pakovanja provjeriti i `scripts/package-desktop.ps1`.

## CI · Build and Test

Na push i na otvaranje ili ažuriranje PR-a GitHub Actions pokreće provjeru na Linuxu. Runner preuzima označeni kod, priprema Temurin 25 i Maven cache te koristi Wrapper iz repozitorija.

```bash
./mvnw --batch-mode --no-transfer-progress clean verify
```

Provjeriti završni Maven sažetak za roditeljski projekat, core, desktop i api. U dijelu Surefire za core provjeriti broj pokrenutih, neuspjelih i preskočenih testova. Izvještaji su u `core/target/surefire-reports/` na računaru koji je izvršio build.

### Šta pokrivaju početni testovi

`DatabaseMigrationResourceTest` provjerava dostupnost V1 datoteke kroz classpath i prisustvo sadržaja. Zasebna provjera MySQL-a počinje praznom bazom. Flyway pokreće V1, validira evidenciju i pri drugom pozivu ne primjenjuje istu migraciju ponovo. Za početnu V1 očekujemo 18 aplikacijskih tabela, uz odvojenu tabelu Flyway historije. Postupak je u [uputama za bazu](database-setup.md).

U S1-7 sačuvati link na run s namjerno oborenim testom na probnoj grani i link na uspješan run nakon uklanjanja tog testa. Oba dokaza pripadaju istoj kartici. Provjeriti da je uzrok prvog pada upravo JUnit assertion.

## CD · Package Windows Desktop

Windows job zavisi od uspješnog CI-a. Prema predloženom uslovu pokreće se za PR, ručno pokretanje i push na main. Običan push na radnu granu može prikazati preskočeno pakovanje. Kod otvorenog PR-a provjeriti zasebno izvršavanje vezano za PR.

Za lokalno ponavljanje na Windowsu x64 iz korijena projekta pokrenuti u PowerShellu s JDK-om 25.

```powershell
jpackage --version
.\mvnw.cmd --batch-mode --no-transfer-progress -pl desktop -am clean verify
.\scripts\package-desktop.ps1
.\desktop\target\distribution\FitnessPromjena\FitnessPromjena.exe
```

Nakon neuspješne komande prvo ispraviti uzrok. Maven priprema desktop JAR i runtime biblioteke, a JPackage izrađuje aplikacijski direktorij s vlastitim runtimeom. Pokretanje ide preko klase `ba.fitnesspromjena.desktop.Launcher`. Upload obuhvata cijeli direktorij distribucije.

## Provjera preuzetog ZIP-a

1. U GitHub Actions otvoriti run za tačan commit. Zabilježiti SHA i link.
2. Preuzeti Windows artifact, raspakovati u novu putanju s razmacima i provjeriti prisustvo izvršne datoteke, direktorija app i runtime.
3. Na drugom računaru otvoriti aplikaciju, potvrditi naslov i poruku FXML kontrolera, zatvoriti prozor i ponoviti pokretanje.
4. Upisati verziju Windowsa, osobu, datum i ishod. Tvrdnju o radu bez instaliranog JDK-a evidentirati samo ako je to provjereno.

| Simptom | Prva provjera |
|---|---|
| Linux javlja Permission denied za mvnw | `git ls-files --stage mvnw` treba pokazati 100755. |
| Maven završava bez testova | Provjeriti core Surefire sažetak, nazive testova i eventualni skip parametar. |
| ZIP se raspakuje, prozor se ne otvara | Provjeriti cijeli runtime, Windows JavaFX biblioteke, putanju FXML-a i naziv početne klase. |
| Uspješan build bez artefakta | Provjeriti događaj koji je pokrenuo workflow, uslov Windows joba i upload putanju. |

Dokaze vezati za [zapisnik sprinta](sprints/sprint-01.md) i YouTrack. Za trajnu distribuciju priložiti provjereni ZIP uz GitHub Release.

## Automatizovano integracijsko testiranje

Počevši od Sprinta 2, CI proces uključuje unit i
integracijske testove.

Maven Surefire izvršava unit testove, dok Maven
Failsafe izvršava integracijske testove tokom
integration-test i verify faza.

Integracijski testovi koriste izolovanu MySQL bazu
koju pokreće Testcontainers. Flyway priprema strukturu
baze prema verzionisanim migracijama.

Rezultati testiranja dostupni su kroz GitHub Actions
Artifacts u obliku testnih izvještaja.

Windows distribucijski paket generiše se nakon
uspješnog završetka CI provjera.
