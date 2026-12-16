# BlueStars — završna kontrolna lista

Ovaj dokument prati samo mobilni dio za **agenta** i **operativnog radnika**. Menadžerska aplikacija je izvan ovog obima i radi je drugi član tima.

## Recepcija i rezervacije

- [x] Pretraga dostupnih soba po periodu, kapacitetu i tipu sobe.
- [x] Zaštita od preklapanja termina u servisu i bazi.
- [x] Odrasli i djeca kao zasebne vrijednosti; ukupni broj je ograničen kapacitetom sobe.
- [x] Broj potvrde rezervacije, istorija statusa i audit zapis.
- [x] Samo noćenje, noćenje s doručkom, polupansion i puni pansion.
- [x] Vikend i spa paket s opisom, količine usluga po noćenju ili boravku, promocija i jednokratni vaučer.
- [x] Serverski predračun uz ponovnu provjeru cijene i raspoloživosti pri potvrdi. Sam pregled cijene ne blokira sobu i ne koristi vaučer.
- [x] Kontakt nosioca rezervacije, platilac, kanal prodaje, vanjski broj, najavljeno vrijeme dolaska i odlaska i posebni zahtjevi.
- [x] Pretraga po potvrdi, nosiocu ili vanjskoj referenci.
- [x] Lista čekanja s kontaktom, terminom i brojem gostiju. Rezervisanjem iz upita zatvara se unos i čuva veza s rezervacijom.
- [x] Promjena sobe, datuma dolaska i datuma odlaska uz provjeru kapaciteta, zauzetosti, verzije rezervacije i uplaćenog iznosa. Premještaj tokom boravka kreira čišćenje prethodne sobe.
- [x] Snapshot cijene na rezervaciji: kasnija promjena kataloga ne mijenja postojeću rezervaciju.
- [x] Raščlanjen prikaz cijene u detaljima rezervacije.

## Uplate i životni ciklus

- [x] Depozit s rokom i statusom `PENDING_DEPOSIT`. Istek roka oslobađa sobu i rezervisani vaučer.
- [x] Potvrda rezervacije kada evidentirane uplate dosegnu depozit.
- [x] Ručna evidencija primljene gotovinske uplate, uplate karticom, bankovnog prenosa ili drugog načina plaćanja. Knjiga uplata čuva korekciju, storno i djelimični ili puni povrat povezan s originalnom uplatom.
- [x] Zaštita od preplate i smanjenja boravka ispod već plaćenog iznosa.
- [x] Otkazivanje rezervacije koja čeka depozit ili je potvrđena; no-show samo za potvrđenu rezervaciju na dan dolaska ili kasnije.
- [x] Za otkazane ili istekle rezervacije i no-show prikazuje se iznos za povrat ako je nešto uplaćeno.
- [x] Izdavanje demo računa u PDF-u poslije odjave i podmirenja rezervacije.

## Prijava, odjava i radnici

- [x] Evidencija svih gostiju i jednog glavnog gosta prije check-ina.
- [x] Claim check-ina, check-in i upis u knjigu gostiju.
- [x] Check-out mijenja sobu u `DIRTY` i kreira zadatak čišćenja.
- [x] Operativni radnik ima listu zadataka i potvrdu obavljenog posla. Čišćenje vraća sobu u `READY`.
- [x] Ekrani, rute i klijentski servisi za hotelske troškove i štete uklonjeni su iz mobilne aplikacije. Postojeće tabele i API-ji zadržani su zbog podataka i kompatibilnosti s menadžerskim dijelom.

## Preostali rad na rezervacijama

- [ ] Grupna rezervacija više soba u jednoj transakciji, s grupnim dosjeom i blokom soba.
- [ ] Čuvanje opcija ponude i slanje ponuda i potvrda gostima.
- [ ] Pravila obračuna penala za otkazivanje i nedolazak te raspodjela računa na više platilaca.

Kanal prodaje i vanjsku referencu recepcija evidentira ručno. Paketi su stavke ponude s opisom i cijenom.

## Završne provjere

- [x] Backend kompajliranje.
- [x] TypeScript provjera mobilne aplikacije.
- [x] Ciljani unit test obračuna statusa plaćanja.
- [x] Izolovani test novog obračuna cijene i depozita bez baze.
- [x] PostgreSQL/Flyway integraciona provjera nove ponude, depozita i zaštite od direktne preplate.
- [x] Integracione provjere isteka depozita, oslobađanja vaučera, konverzije liste čekanja, promjene sobe i punog povrata iz više koraka.
- [x] Integraciona provjera odjave, automatskog zadatka i potvrde čišćenja jednim klikom. Ponovljeni klik ne duplira završetak.
- [x] Prijava recepcionera i probni predračun u web pregledniku. Dva noćenja, polupansion i vikend paket dali su ukupno 270 BAM uz 50 BAM depozita.
- [ ] Ručni demo kompletne putanje: kreiranje → depozit → gosti → check-in → check-out → čišćenje.

## Lokalni web pregled

Kad je port 8080 zauzet, backend i web mogu koristiti odvojene lokalne portove.

Pokreni backend u korijenu repozitorija sa podešenim demo okruženjem.

```powershell
$env:SERVER_ADDRESS = '127.0.0.1'
$env:BLUESTARS_CORS_ALLOWED_ORIGINS = 'http://127.0.0.1:8082,http://localhost:8082'
.\tools\local-demo\Start-DemoBackend.ps1 -ServerPort 8083
```

Pokreni web u direktoriju `Projektovanje/frontend/blueStars-mobile`.

```powershell
$env:BLUESTARS_API_PROFILE = 'development'
$env:BLUESTARS_API_URL = 'http://127.0.0.1:8083/api/v1'
npm run web -- --host localhost --port 8082
```

Otvori [lokalnu aplikaciju](http://127.0.0.1:8082/).
