# CI/CD · Sprint 2

Izvor je [.github/workflows/ci.yml](../.github/workflows/ci.yml). Workflow se pokreće na push, pull_request i workflow_dispatch.

## Build and Test

Ubuntu, Temurin 25, Docker i Maven Wrapper. Komanda `./mvnw --batch-mode --no-transfer-progress clean verify` pokreće Surefire i Failsafe uz MySQL Testcontainers. Flyway primjenjuje migracije na izolovanoj instanci. Pokrenuti i na Windowsu s `.\mvnw.cmd` iz korijena repozitorija.

Artefakt test-reports s brojem izvršavanja čuva se 14 dana. Pregledati izvještaje core/target/surefire-reports, core/target/failsafe-reports i desktop/target/surefire-reports. Korak se pokušava izvršiti i poslije pada testova. Provjeriti da očekivani izvještaji postoje i da nema preskočenih testova.

## Package Windows Desktop

Windows job zavisi od uspjeha prvog joba. Postojeći workflow nema dodatni filter po grani. U slučaju preskakanja prvo pregledati rezultat i eventualno otkazivanje prvog joba. Windows job gradi desktop sa zavisnostima uz -DskipITs i pokreće scripts/package-desktop.ps1. MySQL integracije se provjeravaju na Ubuntu jobu.

Artefakt FitnessPromjena-Windows-x64 s brojem izvršavanja preuzima se iz direktorija desktop/target/distribution i čuva 30 dana. Pokretanje raspakovanog programa i objavu izdanja provjerava tim prema [postupku za v0.2.0](release-0.2.0.md).
