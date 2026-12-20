# Fitness Promjena v0.3.0 · Vježbe i treninzi

## Priprema

1. Pregledati [izmjene](../CHANGELOG.md) i [odluke sa reviewa](sprints/sprint-03.md). Provjeriti da su projekat, roditelj sva tri modula i Windows paket na 0.3.0.
2. Pokrenuti provjere iz korijena projekta uz JDK 25 i Docker s Linux kontejnerima.

```powershell
.\mvnw.cmd -v
docker version
.\mvnw.cmd --batch-mode --no-transfer-progress clean verify
```

U core i desktop Surefire izvještajima te core Failsafe izvještajima provjeriti greške, preskočene testove i izvršavanje sprintThreeReviewPreservesAssignmentThroughCompletion. Za postojeću V1 bazu obustaviti upise, napraviti sigurnosnu kopiju i primijeniti [FP-28](fp-28.md). Za svježu bazu slijediti [upute](database-setup.md). Obje migracije moraju biti uspješne. Za povratak na staru verziju koristiti provjerenu kopiju baze prije migracije i odgovarajuću verziju aplikacije.

## Provjera Windows paketa

Nakon pregleda i spajanja PR-a otvoriti uspješni push na main. Zabilježiti puni SHA i URL izvršavanja. Provjeriti oba posla i preuzeti FitnessPromjena-Windows-x64 s istog izvršavanja. Sačuvati originalni ZIP. Raspakovati kopiju u čisti direktorij i provjeriti sljedeće uz testnu bazu i FP_DB_* u okruženju aplikacije.

- [ ] FitnessPromjena.exe učitava prijavu uz priložene app i runtime direktorije.
- [ ] Administrator i trener vide odgovarajuće opcije. Odjava uklanja podatke prethodne sesije.
- [ ] Aktivnom klijentu dodijeliti jedan direktan trening i drugi iz šablona. Izmjena šablona ostavlja sačuvane detalje dodjele.
- [ ] Otkazivanje se vidi u historiji i nakon ponovne prijave. Provjeriti čitanje probne obavijesti prema [FP-27](fp-27.md).
- [ ] Blokada uklanja klijenta iz nove dodjele. Odblokiranje vraća pristup i čuva historiju.

## Objava

U GitHub Releases kreirati nacrt za novi tag v0.3.0 na provjerenom commitu. Ako je main u međuvremenu napredovao, odabrati provjereni SHA. Postojeći tag ne pomjerati. Priložiti provjereni Windows ZIP i njegov SHA-256 iz Get-FileHash. Pregledati nacrt prije objave. macOS demo s lokalnim testnim podacima distribuira se odvojeno.

## Tekst za GitHub Release

**Fitness Promjena v0.3.0 — Vježbe i treninzi**

Trener može pretraživati klijente, pripremiti katalog vježbi i dodijeliti trening direktno ili iz šablona. Svaka dodjela zadržava svoje vježbe i serije. Dashboard prikazuje statuse i historiju, a trener dobija obavijesti o završenim i prekinutim treninzima. Pristup klijenta moguće je blokirati i ponovo omogućiti.

Windows x64 paket uključuje Java runtime. Potrebni su zaseban MySQL, migracije V1 i V2 te konfiguracija veze. Prije nadogradnje sačuvajte kopiju baze. REST API i mobilni interfejs planirani su za Sprint 4.
