# Pillion Test 4.9

Open deze map in Android Studio en kies androidApp (debug). De Gradle-wrapper is inbegrepen. De app gebruikt compile SDK 37, target SDK 36 en applicationId app.pillion.sdltest45. Gebruik maar één actieve SDL-sessie tegelijk.

## Verbindingsroutine bij stilstand

1. Verbind Bluetooth met de Yamaha en laat MyRide-Link automatisch opstarten.
2. Selecteer in Android het opgeslagen Yamaha-WiFi-netwerk. Probeer opnieuw als het mislukt en controleer of de telefoon verbonden blijft.
3. Open Pillion Test 4.9. Gebruik het Motorize-compatibele SDL-profiel met TCP 192.168.0.1 en poort 12345. Laat Dedicated dash uit.
4. Tik op Start mirroring en kies Hele scherm voor alle zichtbare menu’s. Eén app kan vervolgschermen missen, bijvoorbeeld Melden in Flitsmeister.
5. Houd op de Yamaha de navigatieknop lang ingedrukt en kies Accept. Na het eerste beeld en volledige activatie worden de zeven presets automatisch aangevraagd.

De automatische netwerkkeuze na Bluetooth is verwijderd. De bestaande WiFi-verbinding van Android blijft intact. Schakel Handlebar in voor muisklikken en desgewenst Fixed landscape voor automatisch draaien na de start.

 ## Geheugencontrole in 4.9

De ADB-status wordt pas gevolgd bij de configuratie van Dedicated dash. Bij het sluiten van de activiteit wordt de waarnemer geannuleerd en de verwijzing naar het toestemmingsvenster gewist. De SDL-opname gebruikt de applicatiecontext en een callback met zwakke verwijzingen. Bij Stop laat de callback de service direct los. De callback meldt zich af zodra Android de stop bevestigt.

LeakCanary blijft actief in debug. Gebruik voor controle bij stilstand de optie Hele scherm, stop de sessie en sluit Pillion met Terug. Controleer het log op onStop en service destroyed. Alleen nieuwe meldingen uit app.pillion.sdltest45 na installatie van 4.9 zijn relevant. Eerdere dumps van 4.4 horen bij app.pillion.sdltest. Deel geen ruwe geheugendumps.

## Veilig testen bij stilstand

**Hele scherm** blijft de aanbevolen optie. Test 4.9 werkt Test 4.8 bij en staat naast Test 4.4. Controleer na installatie de Handlebar-toegankelijkheid van 4.9. Stop eerst Test 4.4 en laat de bestaande Yamaha Bluetooth-koppeling intact.

**Eén app** is een experiment. Open eerst Motorize of Flitsmeister, wacht totdat de app klaar is en ga terug naar Pillion. Kies in het Android-venster één app en selecteer de geopende app uit Recente apps. Annuleer als alleen het volledige scherm beschikbaar is. Houd de gekozen app vooraan, schermvullend en zichtbaar. Schakel niet tussen deelmodi tijdens de test.

Na de aanvraag van de videostream probeert Pillion in beide modi vanaf Android 14 na 15 seconden zonder eerste frame te stoppen. Die controle herkent geen wit beeld met geleverde frames en werkt alleen zolang Android reageert. De keuze wordt alleen door Android getoond.
 Bij het wisselen naar één app liep Android op de testtelefoon vast. De oorzaak in Android is niet verholpen. Stop de sessie en wacht tot de deelindicator weg is. Een nieuwe start vereist bij een actieve opname de stopmelding van Android, het einde van de service en twee seconden rust. Probeer bij een melding later opnieuw. Bij een blijvende blokkering niet verder testen.

Zonder verbonden Handlebar-service geeft Start een waarschuwing. Kies Toegankelijkheid en controleer de verbinding voordat je opnieuw start. Doorgaan zonder klik laat de spiegeling beschikbaar. De diagnose registreert de opnamestappen onder sdl controls: capture.

## Eenmalig instellen bij stilstand

Kies het SDL-profiel. Onder Settings → Pillion Test · SDL 4.9 vind je de instellingen voor beeld en bediening.

- **Fixed landscape during mirroring** vraagt om liggende stand met een transparant venster van één pixel. Sta Weergeven boven andere apps toe voor Pillion Test. Stond de schakelaar in Test 3 al aan, kies dan Allow Appear on top. Geef ook Systeeminstellingen wijzigen voor de rotatievergrendeling. De app verwijdert het venster en herstelt de opgeslagen rotatie na afloop. Heropen de app na een geforceerde stop. Sommige apps of telefoons kunnen alsnog portrait afdwingen.
- **Enable handlebar input** schakelt de invoer in. Activeer in Android onder Toegankelijkheid → Geïnstalleerde apps de service Pillion Test 4.9 · Handlebar. Controleer of er **Handlebar service connected** staat. Test 4.9 vraagt voor muisbediening extra rechten om venstergrenzen te bepalen en tikken uit te voeren. Controleer de service na een update en schakel deze zo nodig uit en weer in. Handlebar opent of bedient geen WiFi-instellingen. De diagnose herkent Motorize, Flitsmeister en Pillion. Overige apps krijgen het label other.
- **Mouse pointer** staat standaard aan. Met de schuifregelaar kies je de snelheid van 1 tot 5. Schakel Mouse pointer uit om terug te gaan naar D-pad.

## Elke rit

1. Verbind de telefoon met de wifi van het dashboard. Standaard zijn het adres 192.168.0.1, de poort 12345 en USB-voorrang uit. Een leeg adres kiest alleen USB.
2. Laat Dedicated dash display uit. Start mirroring en kies het hele scherm of één app. Houd de gedeelde app zichtbaar op de voorgrond van de telefoon. Begin met een schermvullend venster. Activeer navigatie op de Yamaha.
3. Zodra het eerste spiegelbeeld is verwerkt en de Yamaha de navigatie volledig heeft geactiveerd, vraagt Pillion automatisch alle zeven presets aan. Na een nieuwe SDL-verbinding gebeurt dit opnieuw. Onder Settings kun je de antwoorden bekijken en zo nodig Retry preset subscriptions kiezen.
4. De witte pijl verschijnt alleen in het beeld op de Yamaha. Na vijf seconden verdwijnt hij en bij beweging keert hij terug op de vorige positie. De punt van de pijl bepaalt waar je tikt. Een gele ring meldt dat de tik is verstuurd.

| Preset | Muis | D-pad |
| --- | --- | --- |
| 0 | Terug | Terug |
| 1 | Tik, lang voor lange aanraking | OK |
| 2 en 3 | Links en rechts | Links en rechts |
| 4 en 5 | Omhoog en omlaag | Omhoog en omlaag |
| 6 | Centreren | Recente apps, in Pillion Tab |

Bij vasthouden versnelt de muispijl. Na vijf seconden stopt de beweging ook als de loslaatmelding ontbreekt. Druk dan opnieuw. Android past een tik toe op het echte telefoonscherm. Bij verborgen projectie, onduidelijke afmetingen of een bedekkend venster kan de app een tik overslaan. Android geeft geen identificatie van de gekozen app door via de schermopname. Vermijd appwissels en overlappende vensters tijdens een klik.

Bij een vergrendeld toestel of gestopte schermopname stuurt Pillion geen systeemacties door. Voor wifi, de stand en stuurbediening is geen ADB nodig. Het afzonderlijke experimentele virtuele scherm voor gebruik bij vergrendeling gebruikt nog wel de bestaande ADB-route.

## Diagnose

Test bij stilstand eerst de + en − knoppen en het menu van Motorize, daarna Flitsmeister. Wissel niet direct naar een andere deelmodus. Noteer de zichtbare reacties en kies **Copy SDL log**.

- BUTTONDOWN start de beweging en BUTTONUP stopt haar. Bij OK bepaalt SHORT of LONG de duur. dash en phone zijn de coördinaten op de Yamaha en telefoon. tap=completed meldt dat Android de aanraking uitvoerde. Controleer de reactie in de app. skipped, cancelled of timeout helpen bij de diagnose.
- window is de laatste venstermelding. ageMs is de leeftijd daarvan in milliseconden. Het label is een aanwijzing en kan bij een overgang achterlopen. unknown betekent dat er nog geen melding is.
- global toont de aangevraagde Android-actie. Android accepted geeft aan dat Android de opdracht accepteerde. De app kan deze alsnog negeren. Android rejected betekent dat Android de actie weigerde. skipped vermeldt waarom er geen opdracht is verzonden.
- Copy SDL log kopieert maximaal 600 regels. Op deze Samsung bewaart de app de stuurdiagnose ook lokaal buiten de back-up en laadt bij herstart maximaal 400 eerdere regels. Het bestand wordt boven 192 KiB ingekort. Controleer de inhoud voordat je het log deelt.

## Herkomst

Lokale PR #19 (b6e2aae) met de eerdere Diagnostics 4 en de lokale aanpassing van #31.
#23 (2def2a0) aangepast voor de bestaande Bluetooth-engine.
#27 (2f8e458), #30 (c75260c) en #36 (8efbfe8) samengevoegd voor het virtuele scherm, inclusief bijbehorende client en geometrie. De testhelper gebruikt een eigen klasse en poort 28116.
