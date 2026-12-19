# Sprint 3 · Vježbe i treninzi · FP-29

**Zapisnik reviewa i retrospektive** · Planirano izdanje v0.3.0 · Zapis vodi Emir Šabanović

Cilj je da trener odabere aktivnog klijenta, sastavi i dodijeli trening te prati njegov status. Klijentu mora ostati sadržaj dogovoren pri dodjeli čak i kada trener kasnije promijeni šablon.

## Rezultat sprinta

Emir je prijavio uspješan završetak rada na FP-21 do FP-28. Osam funkcionalnih kartica nosi 32 SP. FP-29 nosi još 1 SP. Plan sprinta je 9 kartica i 33 SP. Konačni zbir potvrditi prema prihvaćenim karticama u YouTracku.

| Kartica | Nosilac | SP | Rezultat koji se provjerava |
|---|---|---:|---|
| [FP-21](../fp-21.md) | Delila Osmančević | 5 | Trener dodaje, uređuje i arhivira vježbe. |
| [FP-22](../fp-22.md) | Delila | 5 | Šablon čuva redoslijed vježbi, serije, ponavljanja, težinu i odmor. |
| [FP-23](../fp-23.md) | Azra Kermo | 3 | Trener pronalazi klijenta, otvara profil i može kreirati poziv za aktivaciju. |
| [FP-24](../fp-24.md) | Emir Šabanović | 5 | Trener sastavlja trening direktno ili učitava šablon i prilagođava dodjelu. |
| [FP-25](../fp-25.md) | Emir | 3 | Klijent kroz servis pokreće, završava ili prekida trening. Trener otkazuje dodijeljeni trening. |
| [FP-26](../fp-26.md) | Azra | 5 | Pregled i historija prikazuju detalje dodjele i njen status. |
| [FP-27](../fp-27.md) | Adna Đulan | 3 | Trener dobija jednu obavijest o završetku ili prekidu i može je označiti pročitanom. |
| [FP-28](../fp-28.md) | Adna | 3 | Trener blokira i odblokira klijenta uz očuvanu historiju. |
| FP-29 | Emir | 1 | Demonstracija, povratna informacija, odluka o prijenosu i jedna dogovorena promjena za S4. |

## Review · 19.12.2026.

| Vrijeme u Sarajevu | Učesnici | Povratna informacija |
|---|---|---|
| 12:00 | Projektni tim | Tim je razumio prikazani tok rada i prihvatio rezultat. |
| 18:00 | Trener kao naručilac aplikacije | Trener je prihvatio demonstrirani rezultat sprinta. |

Prema potvrdi Emira Šabanovića prikazane su dodjela treninga i promjena statusa. Nakon izmjene izvornog šablona već dodijeljeni trening zadržao je svoj sadržaj. **Cilj sprinta je prihvaćen.**

**Prijenos u S4.** Nema prijavljenih nedovršenih funkcionalnosti iz FP-21–FP-28. API, mobilna aktivacija i mobilno izvršavanje treninga dio su ranije planiranog opsega S4. Raniji pad testa macOS Intel paketa ostaje zasebno tehničko pitanje distribucije. ARM64 paket je prošao tadašnju provjeru.

**Odluka tokom razvoja.** Emir je pri provjeri FP-24 uočio da obavezan šablon usporava jednokratnu dodjelu. Tim je omogućio sastavljanje treninga od početka i zadržao „Učitaj šablon“ kao opciju. Emir je potvrdio ponovljenu ručnu provjeru i uspješan build.

## Retrospektiva

| Zapažanje | Uticaj | Šta zadržati ili promijeniti |
|---|---|---|
| Ručna proba prije commita otkrila je suvišan korak u FP-24. | Trener sada može dodijeliti jednokratni trening bez punjenja liste šablona. | Zadržati provjeru cijelog toka iz ugla osobe koja koristi aplikaciju. |
| Jedan build je tek nakon više od osam minuta prijavio pogrešan JavaFX import u desktopu. | Vrijeme je potrošeno na čekanje prije prve povratne informacije. | Kod izmjena desktopa prvo provjeriti kompilaciju, zatim pokrenuti puni build. |
| Nakon ponovnog pokretanja IntelliJ-a prijava je bila nedostupna uz nedostajuće varijable baze. | Simptom je izgledao kao problem s lozinkom. | Prvo provjeriti dostupnost konfiguracije i baze bez ispisa tajni. |

**Dogovor za Sprint 4.** Prije otvaranja PR-a za svaku zaštićenu API rutu koja pristupa podacima klijenta autor prilaže rezultate tri provjere.

| Slučaj | Očekivanje |
|---|---|
| Vlastiti aktivni nalog | Dozvoljena radnja uspijeva nad vlastitim podacima. |
| Tuđi nalog | Pristup je odbijen bez otkrivanja ili izmjene tuđih podataka. |
| Blokirani nalog | Zaštićena radnja je odbijena i kada je sesija otvorena prije blokade. |

Autor PR-a provodi provjere. Predloženi koordinator je Emir Šabanović. Pri prvom takvom PR-u u S4 pregledati rezultate za svaku obuhvaćenu rutu. Mjera uspjeha je 3/3 dokumentovana slučaja po ruti. Datum provjere vezati za datum pregleda tog PR-a.

## Dodatak · ponovljiva provjera nakon reviewa

Sljedeći podaci su primjer za ponavljanje demonstracije. Koristiti testnog trenera, njegovog aktivnog testnog klijenta i razvojnu bazu s primijenjenom V2. Za otkazivanje koristiti novu probnu dodjelu jer je radnja trajna.

1. **Direktna dodjela · 2 min** — Otvoriti Dodjelu treninga. Odabrati klijenta i termin, upisati naziv „Kratki trening“, dodati jednu vježbu i spremiti. Pokazati da novi šablon nije kreiran.
2. **Dodjela iz šablona · 2 min** — U šablon „Noge A“ dodati čučanj s dvije serije po 10 ponavljanja i 120 s odmora te iskorak s 12 ponavljanja. U Dodjeli treninga izabrati „Učitaj šablon“. Samo u dodjeli promijeniti čučanj na 8 ponavljanja u prvoj seriji. Spremiti i zabilježiti ID. U šablonu provjeriti da je ostalo 10.
3. **Očuvanje dodjele · 2 min** — Isti šablon preimenovati u „Noge B“, ukloniti čučanj i spremiti. Ponovo otvoriti šablon da se potvrdi izmjena. U pregledu otvoriti zapis po zabilježenom ID-u. Očekuje se „Noge A“, čučanj s 8 i 10 ponavljanja, odmor 120 s i iskorak.
4. **Promjena statusa · 2 min** — Na tom istom ID-u izabrati „Otkaži trening“. Potvrditi i ponovo otvoriti historiju. Očekuje se promjena ASSIGNED → CANCELLED uz isti sadržaj.
### Dodatni dokaz iz core modula

Uz JDK 25 i pokrenut Docker, iz korijena projekta pokrenuti u PowerShellu

```powershell
.\mvnw.cmd -pl core "-Dit.test=WorkoutAssignmentServiceIT#sprintThreeReviewPreservesAssignmentThroughCompletion" verify
```

U izvještaju core/target/failsafe-reports provjeriti da je navedeni test zaista izvršen i prošao. Test mijenja izvorni šablon, ponovo čita dodjelu, prati ASSIGNED → IN_PROGRESS → COMPLETED i ponavlja završetak. Provjerava sadržaj treninga, jednu obavijest i izolaciju drugog trenera. Mobilni ekran pripada Sprintu 4.
