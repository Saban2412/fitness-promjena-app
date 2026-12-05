# Fitness Promjena v0.2.0 · postupak izdavanja

## Prije PR-a

1. Potvrdi da main sadrži FP-19. Radi na grani chore/FP-20-sprint-review. U YouTracku otvori FP-20 i postavi In Progress.
2. Provjeri JDK 25, Docker Desktop i Linux kontejnere. PowerShell naredbe pokreni iz korijena aplikacije, jednu po jednu. Ako provjera padne, prvo utvrdi uzrok.
3. Održi [review i retrospektivu](sprints/sprint-02.md) s timom. Upiši stvarne ishode i jednu dogovorenu promjenu. Sačuvaj samo anonimizovane dokaze.

```powershell
.\mvnw.cmd -v
docker version
.\mvnw.cmd -pl core "-Dit.test=AccountLifecycleIT,ClientServiceIT,BackupServiceIT" verify
.\mvnw.cmd --batch-mode --no-transfer-progress clean verify
```

U izvještajima potvrdi da su obuhvaćeni core i desktop unit testovi i svih osam IT klasa. U ovoj reviziji očekuje se 40 unit testova i 59 metoda označenih s @Test u IT klasama. Stvarni ishod prepiši iz XML izvještaja. Svi moduli trebaju imati 0.2.0, kao i --app-version u scripts/package-desktop.ps1. Flyway ostaje na V1. Desktop aplikacija ne isporučuje MySQL Server ni mysqldump.

## Pregled i spajanje

Naslov PR-a je FP-20 Sprint 2 review, retrospective and v0.2.0. Poveži YouTrack, dodaj dokaz demonstracije i rezultate. Postavi In Review. Emirove izmjene pregleda drugi član. Provjeri oba joba na posljednjem commitu. Nakon odobrenja i mergea sačekaj zaseban push run za main.

## Provjera paketa

Preuzmi Windows artefakt uspješnog main runa. Zapiši puni commit SHA i URL. Raspakuj cijeli ZIP, sačuvaj app i runtime uz FitnessPromjena.exe. Na drugom Windows računaru ili čistom testnom profilu pripremi testnu bazu, lokalne FP_DB_* varijable za proces koji pokreće EXE i FP_MYSQLDUMP uz profil iz [FP-19](fp-19.md). IntelliJ varijable vrijede samo za programe pokrenute tom konfiguracijom. Provjeri prijavu, ovlaštenja, kreiranje trenera, backup i odjavu. Za release koristi isti ZIP, bez ponovne izgradnje.

## Označavanje tačno provjerenog SHA

Pokreni blok tek nakon završene provjere. Koristi cijeli SHA iz uspješnog push runa za main. Ako tag postoji, zaustavi objavu i provjeri njegovo odredište. Ne pomjeraj postojeći tag.

```powershell
& {
    git fetch origin --tags
    if ($LASTEXITCODE -ne 0) { throw 'Fetch nije uspio.' }
    $sha = (Read-Host 'Puni SHA uspješnog main runa').Trim()
    if ($sha -notmatch '^[a-fA-F0-9]{40}$') { throw 'Neispravan SHA.' }
    git merge-base --is-ancestor $sha origin/main
    if ($LASTEXITCODE -ne 0) { throw 'Commit nije na main.' }
    $existing = git ls-remote --tags origin refs/tags/v0.2.0
    if ($LASTEXITCODE -ne 0 -or $existing) { throw 'Provjeri udaljeni tag.' }
    git show --no-patch --oneline $sha
    git tag -a v0.2.0 $sha -m 'Fitness Promjena v0.2.0'
    if ($LASTEXITCODE -ne 0) { throw 'Lokalni tag nije kreiran.' }
    if ((git rev-list -n 1 v0.2.0) -ne $sha) { throw 'SHA se razlikuje.' }
    git push origin refs/tags/v0.2.0
    if ($LASTEXITCODE -ne 0) { throw 'Slanje taga nije uspjelo.' }
}
```

## GitHub Release

Odaberi postojeći tag v0.2.0. Naziv izdanja je Fitness Promjena v0.2.0 — Core & Auth. Priloži provjereni artefakt preimenovan u FitnessPromjena-0.2.0-Windows-x64.zip. Izostavi SQL, lozinke, konfiguracije i testne podatke.

Predloženi opis izdanja

> Administratori i treneri mogu se prijaviti i odjaviti na Windows desktopu. Administrator može kreirati trenera i izvesti lokalnu bazu. Core podržava jednokratnu aktivaciju klijenta. Mobilni ekran još nije uključen. Potrebna je pripremljena MySQL baza s testnim nalogom. Za backup je potreban mysqldump s lokalnim profilom.

Nakon objave provjeri preuzimanje i uporedi SHA-256 arhive s originalom pomoću Get-FileHash. U FP-20 dodaj linkove na PR, main run, zapisnik i izdanje. Zaključi sprint prema stvarnom broju prihvaćenih kartica i prenesi preostale. Verziju 0.3.0-SNAPSHOT uvedi zasebno na početku S3.
