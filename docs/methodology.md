# Metodologija razvoja i organizacija tima

## Zašto Scrum

Trener može procijeniti upotrebljivost tek kada isproba stvarni tok rada. Tim radi u pet sprintova i nakon svake demonstracije ažurira prioritete. Na primjer, ako trener pri dodjeli mora više puta tražiti istog klijenta, tim može evidentirati problem, dogovoriti očekivani tok i provjeriti poboljšanje na narednom reviewu.

## Raspodjela prema početnom backlogu

| Član | Glavne odgovornosti |
|---|---|
| Emir Šabanović | Vođenje projekta, koordinacija s partnerom, pregled izmjena, Maven struktura, autentifikacija i dodjela treninga |
| Delila Osmančević | Baza i migracije, pristup podacima, vježbe i šabloni |
| Azra Kermo | JavaFX prikazi, korisnički tokovi na desktopu i PDF izvještaji |
| Adna Đulan | CI/CD, infrastruktura testova, backup i mobilna simulacija |

Voditelj koordinira rad s partnerom. U zapisniku planiranja tim evidentira ko uređuje prioritete backloga i ko vodi Scrum događaje. Član koji pripremi PR traži pregled druge osobe. Emirove izmjene pregleda drugi član tima.

## Plan sprintova

| Sprint | Šta partner ili tim može provjeriti | Ciljna verzija |
|---|---|---|
| 1 · Design & Setup | Drugi član priprema bazu i pokreće JavaFX paket. | v0.1.0 |
| 2 · Core & Auth | Trener se prijavljuje i pristupa funkcijama svoje uloge. | v0.2.0 |
| 3 · Vježbe i treninzi | Trener dodjeljuje trening i provjerava očuvanje sadržaja. | v0.3.0 |
| 4 · Klijent i mobilna simulacija | Klijent izvršava trening, a trener vidi rezultat i izvozi PDF. | v0.4.0 |
| 5 · Stabilizacija i isporuka | Tim demonstrira cijeli tok iz distribucijskog paketa. | v1.0.0 |

## Kako vodimo sprint

1. **Planning.** Zapisati cilj, datume, raspoloživost i početni skup kartica. Procjene 1, 2, 3 i 5 SP predstavljaju relativnu složenost. Za promjenu opsega zabilježiti razlog.
2. **Daily Scrum.** Uskladiti naredni korak prema cilju sprinta. Ako je zadatak blokiran, zabilježiti prepreku i osobu koja je rješava.
3. **Review.** Demonstrirati stvarni rezultat, prikupiti povratnu informaciju i povezati odluke s karticama.
4. **Retrospektiva.** Odabrati jednu promjenu u radu tima, odgovornu osobu i datum kada će tim provjeriti učinak.

## Od kartice do spajanja

U YouTracku koristimo Open → In Progress → In Review → Done. Oznake S1-1 do S1-9 pripadaju planu. Git grana, commit i naslov PR-a koriste stvarni YouTrack ID.

| Vrsta rada | Dokaz za Done |
|---|---|
| Implementacija | Kriteriji ispunjeni, odgovarajući testovi prolaze, drugi član pregledao izmjenu, PR spojen i povezan s karticom. |
| Migracija | Zapis uspješne primjene, validacije i ponovljenog pokretanja na razvojnoj bazi. |
| Distribucija | Preuzet paket iz odgovarajućeg runa i potvrđeno pokretanje na drugom računaru. |
| Dogovor i dokumentacija | Pregledan zapis, odluka ili potvrda partnera s odgovarajućim linkom. |

Ako kartica traži više različitih dokaza, provjeriti svaki. Za otvorenu stavku zabilježiti preostali rad i ponovo procijeniti prioritet. U završeni zbir ulaze bodovi kartica koje su u cijelosti završene.
