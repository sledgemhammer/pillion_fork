# Pillion Test 4.9.9

## Bouwen en installeren
Open de uitgepakte projectmap in Android Studio (studio64). De bestaande Gradle-wrapper en projectstructuur zijn behouden. Bouw via Build > Build APK(s) of de terminal:

```powershell
.\gradlew.bat :androidApp:assembleDebug
```

Debug-APK: `androidApp/build/outputs/apk/debug/androidApp-debug.apk`.
Versiecode 24, applicationId `app.pillion.sdltest45`. Met dezelfde ondertekening werkt dit de testapp bij. De oorspronkelijke PR #19 blijft apart.

## 4.9.9 gebruiken bij stilstand

Gebruik het hoofdprofiel van de Samsung en de Handlebar-service van Pillion Test 4.9.9. Schakel de pop-upproef, Enable handlebar input en Mouse pointer in. Start de spiegeling van één app en bevestig alleen de juiste app. Na parkeren verschijnt in Pillion de appstarter. Zoek een app en open deze rechtstreeks. Gebruik geen Home. Met Terug op de telefoon kun je vanuit de andere app teruggaan naar Pillion. Via Terug naar Pillion sluit je de lijst om de spiegeling te stoppen. De knop Apps openen toont de lijst opnieuw.

De joystick verplaatst de dashboardaanwijzer met PRESET_2 tot en met PRESET_5. PRESET_6 centreert. PRESET_1 (OK) probeert één toegankelijke knop in het bevestigde venster te activeren. Lang OK vraagt een lange klik. Globaal Terug, D-pad en gewone telefoontikken zijn in deze modus geblokkeerd. Kaartvlakken, onzichtbare knoppen en dubbelzinnige doelen worden niet ondersteund.

## 4.9.9 – aanwijzer na OK

Bij een korte onderbreking tijdens OK bewaart Pillion de doelapp en de positie van de aanwijzer. Tijdens de onderbreking is invoer geblokkeerd. Pillion controleert het oorspronkelijke venster opnieuw voordat het de knop activeert. Blijft de gedeelde app 1,2 seconde of langer verborgen, dan vervalt de opdracht. Stoppen, vergrendelen of wisselen van venster kan opnieuw starten nodig maken.

Op een S24 Ultra zijn joystickgebeurtenissen en een korte onderbreking nagebootst met een tijdelijke testbuild. De toegankelijkheidsactie in Flitsmeister werd geaccepteerd. De aanwijzer reageerde daarna weer op rechts. Bij 1,5 seconde uitval werd OK geannuleerd. De fysieke Yamaha-joystick en echte schermdeling moeten nog samen worden getest. De testfunctie ontbreekt in het opgeleverde project.


Samsung kan de toegankelijkheidsstructuur verbergen. OK kan de gedeelde app naar voren brengen. Alleen bij overeenkomst van pakket, oorspronkelijk venster, inhoud en afmetingen probeert Pillion de knop te bedienen. Als het venster verandert of de titelbalk buiten beeld ligt, moet je mogelijk opnieuw parkeren. Bij verlies van zichtbaarheid kan opnieuw starten nodig zijn.

## Telefoontest 4.9.8

Op de S24 Ultra bleef Flitsmeister bij het starten van Calculator uit de lijst op 2352 × 1323 staan, zichtbaar en niet geminimaliseerd, stashmodus 2. Een gesimuleerde OK opende de Flitsmeister-instellingen. Het formaat bleef gelijk maar de stashstatus verviel. Bij een test met Calculator als doel kon het venster niet worden bevestigd en werd de opdracht geweigerd. De tests gebruikten een tijdelijke ingang met venstermaten in plaats van MediaProjection. Echte Yamaha-invoer en videoweergave moeten nog live worden gecontroleerd. De testingang zit niet in dit project.

## Parkeermethode van 4.9.7

Zet de S24 Ultra rechtop (1440 × 3120) en open de gewenste app op volledig scherm. Activeer in Pillion de Handlebar-toegankelijkheidsservice en de pop-upproef. Start mirroring, kies één app in Android en bevestig alleen als de getoonde naam klopt. Laat Pillion de beweging afmaken. Open vervolgens rechtstreeks een andere app. Home kan de gedeelde taak minimaliseren. Draaien kan de afmetingen omwisselen.

Pillion vraagt voor de bevestigde app via de Android-launcher 2352 × 1323 aan. Een app kan daarbij haar startscherm openen. Controleer of het bedoelde scherm op de Yamaha staat. Als de aanvraag geen pop-up oplevert, probeert Pillion Recente apps. Als Samsung een kleiner venster oplegt, probeert Pillion dat in liggend formaat te parkeren. Een bestaande pop-up kan zijn eerdere afmetingen behouden. ADB is niet nodig tijdens gebruik. Stuurbediening blijft geblokkeerd tijdens de proef.

## Metingen op de S24 Ultra

Met een tijdelijke teststart vanaf volledig scherm heeft Pillion zelfstandig Flitsmeister en Google Maps op 2352 × 1323 geparkeerd. TomTom GO opende de navigatie in een andere taak en eindigde op 1439 × 825. Alle drie waren zichtbaar, stashmodus 2, niet geminimaliseerd. ADB controleerde de eindstand. De test gebruikte vensterafmetingen in plaats van MediaProjection en gaf het te testen pakket door. Controleer de Android-appkeuze, schermdeling en Yamaha-uitvoer nog op de motor. De tijdelijke teststart zit niet in dit project.

## Historische test 4.9.6

Gebruik de S24 Ultra liggend op 3120 × 1440. Kies één app en bevestig alleen de juiste naam. Houd het scherm liggend tijdens de bewerking. Pillion probeert een venster van 2352 × 1323 te maken en rechts te parkeren. De app controleert na iedere beweging opnieuw de grenzen en de gedeelde afmetingen. Als Samsung de grenzen na het parkeren verbergt, controleer dan zelf de strook en het dashboard.

Bij terugdraaien naar staand kan One UI de breedte en hoogte omwisselen. Voor rechtop gebruik met liggend beeld kun je het scherm in de liggende stand vergrendelen voordat je het toestel draait. Dit geldt dan voor het hele telefoonscherm. Pillion verandert de rotatie-instelling niet. Bij een staand scherm bij de start blijft de kleinere 4.9.5-methode actief.

## Historische test 4.9.5
Schakel de toegankelijkheidsservice en de pop-upproef in. Kies in het Android-deelvenster één app. Bevestig alleen als de getoonde naam klopt. Laat het toestel tijdens de bewegingen liggen. Pillion centreert zo nodig één zichtbare kaart, opent het menu en past na controle maximaal twee hoeken aan. Blijft de kaart buiten beeld, open dan dezelfde app handmatig als pop-up. Controleer het randje en het dashboard. Home kan de taak minimaliseren. De stuurbediening blijft tijdens de proef geblokkeerd.

Op de S24 Ultra voerde de toegankelijkheidsservice met een tijdelijke teststart vanaf volledig scherm de bewegingen uit voor Flitsmeister, TomTom GO en Maps. Alle drie eindigden op 1439 × 825, rechts 120 pixels zichtbaar, stashmodus 2, schaal 1.0. Het doel is 16:9 met tolerantie. Android gaf na het parkeren geen toegankelijke venstergrenzen meer terug. De eindstand is via ADB gemeten. De proef gebruikte vensterafmetingen als vervanging voor de capturemetingen. De Android-keuze, echte MediaProjection en Yamaha-uitvoer vereisen nog een praktijktest. De teststart is verwijderd.

## Eerdere versies

## Wijzigingen 4.9.3 — Recente apps (21-12-2026)
- Praktijktest 4.9.2: het gevraagde Samsung-hoekgebaar leverde geen geverifieerd pop-upvenster op; resize en parkeren werden daarom nooit uitgevoerd. Handmatig Recente apps > app-icoon > pop-upweergave werkte wel.
- Pillion probeert nu eenmalig Recente apps te openen en een uniek klikbaar app-icoon te herkennen aan de exact passende appnaam en toegankelijkheidskenmerken in de Samsung Recents-interface. Daarna kiest het uitsluitend een exact herkende pop-upmenuoptie (Nederlandse en Engelse varianten). Geen gesplitst scherm, geen vaste coördinaten voor deze eerste stap.
- Als een menuonderdeel niet eenduidig via Toegankelijkheid beschikbaar is, verschijnt een melding en wacht Pillion circa 30 seconden op handmatig openen van dezelfde app als pop-up. Ook dan gaat het na gecontroleerde geometrie verder met de bestaande resize- en stashexperimenten. De exacte menu-nodebeschrijvingen van jouw Samsung zijn niet vooraf beschikbaar; automatische herkenning kan daardoor nog mislukken.
- Tijdens de pop-upproef wordt Fixed landscape tijdelijk niet toegepast, ook als de normale schakelaar aan staat. Geen geforceerde rotatie. De normale schakelaar blijft beschikbaar buiten de proef.
- Stuurinvoer blijft in de pop-upproef geblokkeerd; de zwarte beeldmomenten zijn niet opgelost. Extra diagnose vermeldt Recents-herkenning, menukeuze en gemeten venster/capture-afmetingen. Gebruik Copy SDL log.

## Hotfix 4.9.2 (21-12-2026)
Bij de praktijktest om 11:53:35 crashte 4.9.1 op de hoofdthread direct na JA in de pop-upbevestiging. Op regel 178 van PopupPilot.kt verwees handler binnen Button.apply naar de Android View-handler; die was null nadat het bevestigingsvenster was verwijderd. De eigen main-thread Handler heet nu pilotHandler en wordt expliciet aangesproken in de bevestigingsknop. De extra logregel `popup Confirmation accepted; checking app and window.` maakt de volgende test herkenbaar. De WiFi-verbinding viel pas later weg; Android beëindigde de opname eerst door de procescrash (Binder death). De rotatie, pop-upgebaren, veiligheidscontroles en overige functies zijn in deze hotfix ongewijzigd.

## Samengevoegd uit 4.9 en 4.9a
- Uit de eerdere 4.9: handmatige Yamaha-WiFi-verbinding na Bluetooth/MyRide-Link, geen automatische bediening van Android WiFi-instellingen, Gradle-wrapper 9.9.4 en de Kotlin expect/actual compileroptie.
- Uit 4.9a: actieve integratie van de screen wake-lock en pop-upautomatisering in de UI, SDL-service, rotatie en stuurbediening. Beide pakketten hadden dezelfde ScreenAwake- en PopupPilot-bronbestanden, maar in de eerdere 4.9 waren deze nog niet aangesloten.
- Niet meer gebruikte Android WiFi-automatiseringsbestanden verwijderd. De pure retry-hulpcode met unit tests blijft bewaard, zonder actieve aanroep. Het lokale Windows-bestand local.properties is niet meegestuurd; Android Studio gebruikt je eigen SDK-pad.

## Test 1: scherm aanhouden (geen pop-up nodig)
- **Keep screen on during mirroring** staat standaard aan. Begin met parkeren uit.
- Stel de Samsung-schermtime-out tijdelijk kort in, start normale SDL-mirroring en wacht bij stilstand. Test ook terwijl Pillion niet op de voorgrond staat.
- De app vraagt tijdens Broadcasting een aparte SCREEN_DIM_WAKE_LOCK aan (maximaal 8 uur per actieve stream). Dit is een legacy Android-API; Samsung mag dimmen en kan het verzoek negeren. De bestaande PARTIAL_WAKE_LOCK houdt de CPU wakker, apart van het scherm. Er wordt geen systeem-time-out gewijzigd.
- Kies Stop, schakel het dashboard uit of stop Android-schermdeling. De screen wake-lock wordt vrijgegeven bij het verlaten van Broadcasting en expliciet bij Stop, intrekking van MediaProjection, vrijgave van capture en vernietiging van service. Bij procesdood ruimt Android het slot op. De aan/uitknop mag nog steeds handmatig vergrendelen.
- Zoek in Copy SDL log naar `screen awake acquired` en na Stop naar `screen awake released`. Een aangevraagd slot is geen bewijs dat Samsung het scherm daadwerkelijk aanhoudt. Controleer of de oorspronkelijke korte instelling daarna weer gewoon werkt.

## Test 2: automatisch pop-up parkeren (experimenteel, opt-in)
1. Zorg dat Handlebar-toegankelijkheid verbonden is (schakel zo nodig de service uit en weer in na installatie). Laat Dedicated dash uit. Het eerdere Samsung-veeggebaar is niet meer nodig. Geen geforceerde rotatie tijdens deze proef.
2. Settings > Pillion Test · SDL 4.9.3: zet **One app · Samsung popup parking (test)** aan. Dit werkt vanaf de volgende nieuwe capture. Kies **Eén app** in het Android-deelvenster en wijs de gewenste app aan. Geen extra appkiezer. Activeer navigatie op de motor bij stilstand.
3. Bevestig de gevonden app alleen als je daadwerkelijk die app (niet het hele scherm) deelt. Android geeft de geselecteerde pakketnaam niet door. Annuleren of 20 s wachten voert geen gebaren uit.
4. Pillion opent Recente apps en probeert het app-icoon en vervolgens de pop-upmenuoptie te herkennen en te kiezen. De app probeert nooit gesplitst weergeven. Laat Pillion eerst zijn poging afronden. Als de herkenning niet lukt, volg de melding: open dezelfde app zelf via Recente apps > app-icoon > pop-upweergave. Pillion wacht circa 30 seconden op een gecontroleerd pop-upvenster. 
5. Pas als het overeenkomstige pop-upvenster, focus en capture-geometrie tweemaal zijn bevestigd, probeert Pillion een 16:9-formaat (max. 1600 px breed, afhankelijk van vrije ruimte) door één hoek te slepen. Vervolgens probeert het het venster aan de rechterrand te parkeren met één titelbalksleepbeweging. Deze twee hitboxes zijn nog niet op hardware getest. Geen ADB, root of verborgen window-manager-API's.
6. Als focus, apparaat, venstergeometrie of capture veranderen of de gewenste stap niet wordt bevestigd, stopt de automatisering. Parkeer dan handmatig. Er zijn geen blinde herhalingen. Een tijdelijke zwarte weergave tijdens Recente apps of een niet zichtbaar capture-venster is nog mogelijk.
7. Alle stuurknopacties blijven geblokkeerd voor de gehele capture, ook als je parkeren annuleert. De 4.8-mapping bedient fysieke schermcoördinaten en kan bij een geparkeerde app de verkeerde voorgrondapp raken. PRESET-diagnostiek blijft werken. Stop en schakel de proef uit om de oorspronkelijke werking te herstellen.
8. Stop mirroring en controleer de scherm-time-out. De pop-up wordt niet automatisch gesloten. Gebruik **Copy SDL log** om de resultaten rechtstreeks via het klembord te delen.

De telefoon en Yamaha hoeven niet met ADB verbonden te zijn voor normaal gebruik. De aparte, bestaande Dedicated Dash-implementatie gebruikt nog wel ADB en hoort uit te staan tijdens deze proef.

## Validatie
Dit project combineert de twee aangeleverde 4.9-pakketten. De Gradle-build kon in deze omgeving niet worden uitgevoerd: de wrapper moet de distributie ophalen, wat door de netwerkbeperking faalt; er is ook geen lokale Android SDK. De automatische pop-upgebaren en het schermslot moeten op je fysieke Samsung worden getest. Zie het logboek voor elke stap (regels met `sdl controls: popup` en `screen awake`).

---

# Basisfunctionaliteit en verbindingsroutine

Open deze map in Android Studio en kies androidApp (debug). De Gradle-wrapper is inbegrepen. De app gebruikt compile SDK 37, target SDK 36 en applicationId app.pillion.sdltest45. Gebruik maar één actieve SDL-sessie tegelijk.

## Verbindingsroutine bij stilstand

1. Verbind Bluetooth met de Yamaha en laat MyRide-Link automatisch opstarten.
2. Selecteer in Android het opgeslagen Yamaha-WiFi-netwerk. Probeer opnieuw als het mislukt en controleer of de telefoon verbonden blijft.
3. Open Pillion Test 4.9.3. Gebruik het Motorize-compatibele SDL-profiel met TCP 192.168.0.1 en poort 12345. Laat Dedicated dash uit.
4. Tik op Start mirroring en kies Hele scherm voor alle zichtbare menu’s. Eén app kan vervolgschermen missen, bijvoorbeeld Melden in Flitsmeister.
5. Houd op de Yamaha de navigatieknop lang ingedrukt en kies Accept. Na het eerste beeld en volledige activatie worden de zeven presets automatisch aangevraagd.

De automatische netwerkkeuze na Bluetooth is verwijderd. De bestaande WiFi-verbinding van Android blijft intact. Schakel Handlebar in voor muisklikken en desgewenst Fixed landscape voor automatisch draaien na de start.

## Geheugencontrole in 4.9.3

De ADB-status wordt pas gevolgd bij de configuratie van Dedicated dash. Bij het sluiten van de activiteit wordt de waarnemer geannuleerd en de verwijzing naar het toestemmingsvenster gewist. De SDL-opname gebruikt de applicatiecontext en een callback met zwakke verwijzingen. Bij Stop laat de callback de service direct los. De callback meldt zich af zodra Android de stop bevestigt.

LeakCanary blijft actief in debug. Gebruik voor controle bij stilstand de optie Hele scherm, stop de sessie en sluit Pillion met Terug. Controleer het log op onStop en service destroyed. Alleen nieuwe meldingen uit app.pillion.sdltest45 na installatie van 4.9.3 zijn relevant. Eerdere dumps van 4.4 horen bij app.pillion.sdltest. Deel geen ruwe geheugendumps.

## Veilig testen bij stilstand

**Hele scherm** blijft de aanbevolen optie. Test 4.9.3 werkt Test 4.8, 4.9, 4.9a, 4.9.1 of 4.9.2 bij en staat naast Test 4.4. Controleer na installatie de Handlebar-toegankelijkheid van 4.9.3. Stop eerst Test 4.4 en laat de bestaande Yamaha Bluetooth-koppeling intact.

**Eén app** is een experiment. Open eerst Motorize of Flitsmeister, wacht totdat de app klaar is en ga terug naar Pillion. Kies in het Android-venster één app en selecteer de geopende app uit Recente apps. Annuleer als alleen het volledige scherm beschikbaar is. Houd bij uitgeschakelde pop-upautomatisering de gekozen app vooraan, schermvullend en zichtbaar. Volg anders de afzonderlijke pop-uptest hierboven. Schakel niet tussen deelmodi tijdens de test.

Na de aanvraag van de videostream probeert Pillion in beide modi vanaf Android 14 na 15 seconden zonder eerste frame te stoppen. Die controle herkent geen wit beeld met geleverde frames en werkt alleen zolang Android reageert. De keuze wordt alleen door Android getoond.
 Bij het wisselen naar één app liep Android op de testtelefoon vast. De oorzaak in Android is niet verholpen. Stop de sessie en wacht tot de deelindicator weg is. Een nieuwe start vereist bij een actieve opname de stopmelding van Android, het einde van de service en twee seconden rust. Probeer bij een melding later opnieuw. Bij een blijvende blokkering niet verder testen.

Zonder verbonden Handlebar-service geeft Start een waarschuwing. Kies Toegankelijkheid en controleer de verbinding voordat je opnieuw start. Doorgaan zonder klik laat de spiegeling beschikbaar. De diagnose registreert de opnamestappen onder sdl controls: capture.

## Eenmalig instellen bij stilstand

Kies het SDL-profiel. Onder Settings → Pillion Test · SDL 4.9.3 vind je de instellingen voor beeld en bediening.

- **Fixed landscape during mirroring** vraagt om liggende stand met een transparant venster van één pixel. Sta Weergeven boven andere apps toe voor Pillion Test. Stond de schakelaar in Test 3 al aan, kies dan Allow Appear on top. Geef ook Systeeminstellingen wijzigen voor de rotatievergrendeling. De app verwijdert het venster en herstelt de opgeslagen rotatie na afloop. Heropen de app na een geforceerde stop. Sommige apps of telefoons kunnen alsnog portrait afdwingen.
- **Enable handlebar input** schakelt de invoer in. Activeer in Android onder Toegankelijkheid → Geïnstalleerde apps de service Pillion Test 4.9.3 · Handlebar. Controleer of er **Handlebar service connected** staat. Test 4.9.3 vraagt voor muisbediening extra rechten om venstergrenzen te bepalen en tikken uit te voeren. Controleer de service na een update en schakel deze zo nodig uit en weer in. Handlebar opent of bedient geen WiFi-instellingen. In de pop-upproef worden de stuurknopacties voor de hele capture geblokkeerd. De diagnose herkent Motorize, Flitsmeister en Pillion. Overige apps krijgen het label other.
- **Mouse pointer** staat standaard aan. Met de schuifregelaar kies je de snelheid van 1 tot 5. Schakel Mouse pointer uit om terug te gaan naar D-pad.

## Elke rit

1. Verbind de telefoon met de wifi van het dashboard. Standaard zijn het adres 192.168.0.1, de poort 12345 en USB-voorrang uit. Een leeg adres kiest alleen USB.
2. Laat Dedicated dash display uit. Start mirroring en kies het hele scherm of één app. Houd de gedeelde app zichtbaar op de voorgrond van de telefoon, tenzij je de afzonderlijke pop-uptest hierboven uitvoert. Begin met een schermvullend venster. Activeer navigatie op de Yamaha.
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
