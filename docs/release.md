# Izdanje v0.1.0

## Priprema PR-a

1. Provjeriti status S1-1 do S1-8 i unijeti rezultate reviewa i retrospektive u [zapisnik](sprints/sprint-01.md).
2. Na ažurnoj grani main kreirati radnu granu za S1-9 sa stvarnim ID-em iz YouTracka.
3. U roditeljskom POM-u promijeniti verziju projekta s `0.1.0-SNAPSHOT` na `0.1.0`. U core, desktop i api POM-u uskladiti `parent/version` i eventualne eksplicitne verzije vlastitih modula. Zadržati reference `${project.version}`. Provjeriti da je verzija JPackagea 0.1.0. Oznaka migracije ostaje V1.
4. Provjeriti da CHANGELOG opisuje samo potvrđene funkcije. Zamijeniti naslov radne verzije naslovom `## 0.1.0 — GGGG-MM-DD` sa stvarnim datumom i ukloniti uputu za pripremu.
5. Pokrenuti `./mvnw clean verify` ili na Windowsu `.\mvnw.cmd clean verify`. Pregledati diff i otvoriti PR. Drugi član pregleda Emirove izmjene.
6. Nakon mergea provjeriti oba joba za push na main. Preuzeti i testirati upravo taj Windows ZIP. Zapisati cijeli commit SHA iz tog runa.

## Označavanje provjerenog commita

U komandama zamijeniti PROVJERENI_SHA stvarnim hashom. Ako `git ls-remote` već vrati tag, provjeriti na koji commit pokazuje i zaustaviti kreiranje novog taga s istim imenom.

```bash
git fetch origin --tags
git ls-remote --tags origin refs/tags/v0.1.0
git show --no-patch --oneline PROVJERENI_SHA
git tag -a v0.1.0 PROVJERENI_SHA -m "Fitness Promjena v0.1.0"
git rev-list -n 1 v0.1.0
git push origin refs/tags/v0.1.0
```

Prije slanja uporediti rezultat rev-list s punim SHA-om runa. U predloženom workflowu push samog taga pokreće CI, dok Windows job koristi uslov za main, PR ili ručno pokretanje. Priložiti već testirani ZIP istog SHA-a s main.

## GitHub Release

U Releases otvoriti nacrt izdanja i izabrati postojeći tag v0.1.0. Preuzeti artefakt preimenovati u `FitnessPromjena-0.1.0-Windows-x64.zip` i dodati ga u Assets. Automatske arhive izvornog koda služe za preuzimanje koda. Nakon objave provjeriti korisnički ZIP preko linka iz izdanja.

### Prijedlog teksta izdanja

**Fitness Promjena v0.1.0 — Početna desktop aplikacija**

Ovo izdanje omogućava provjeru pokretanja desktop aplikacije na Windowsu x64. Preuzmite FitnessPromjena-0.1.0-Windows-x64.zip, raspakujte cijelu arhivu i pokrenite FitnessPromjena.exe. Ostavite app i runtime uz izvršnu datoteku. Prvi ekran prikazuje naziv aplikacije i potvrdu učitavanja. Prijava i rad s klijentima planirani su za naredne verzije.

## Nakon objave

U S1-9 upisati stvarni SHA, rezultat provjere, link na run i Release. Zaključiti sprint prema stvarno završenim karticama. Razvojnu verziju `0.2.0-SNAPSHOT` pripremiti kao zasebnu izmjenu na početku S2.
