# DuoView

Android-App, die ein **Amazon Fire HD 8 (10. Gen, Fire OS 7 / Android 9)** zu einem festen Anzeigegerät für zwei Webseiten macht. Die beiden Seiten laufen im Querformat nebeneinander im Vollbild, getrennt durch einen verschiebbaren Balken. Darüber zeigt eine schmale Leiste Datum, Akkustand und Uhrzeit. DuoView übernimmt die Home-Taste und erholt sich selbst von WLAN-Aussetzern, Server-Neustarts und abgestürzten WebView-Prozessen.

![Hauptansicht mit eingeblendeter Werkzeugleiste links](screenshots/hauptansicht-werkzeugleiste.png)

| Ziehen zum Neuladen | Fehler mit automatischem Neuladen | Einstellungen |
|---|---|---|
| ![Ziehen zum Neuladen](screenshots/ziehen-zum-neuladen.png) | ![Fehler-Overlay](screenshots/fehler-overlay.png) | ![Einstellungen](screenshots/einstellungen.png) |

*Aufgenommen im Emulator mit Fire-HD-8-Profil (Android 9, 1280×800, 213 dpi) und zwei lokalen Testseiten.*

## Funktionen

- Zwei WebViews links/rechts, **Trennbalken** ziehbar (20–80 %), Doppeltipp = 50/50, Verhältnis wird gespeichert
- **Vollbild** (Immersive Sticky), Querformat, Bildschirm bleibt an
- **Datum, Akkustand und Uhrzeit** in einer schmalen Leiste oben (abschaltbar; Akku wird unter 15 % rot, beim Laden mit Blitz)
- **Ziehen zum Neuladen:** Seite oben nach unten ziehen. Funktioniert auch bei Web-Apps, die in einem eigenen Container scrollen, und auf dem Fehler-Overlay (abschaltbar)
- **Werkzeugleiste pro Seite** über den kleinen Griff (anfangs unten in der äußeren Ecke, lässt sich frei verschieben, die Position wird gespeichert): Zurück, Vor, Neu laden, Neu laden ohne Cache, Startseite, Zoom −/+, Beide neu laden, Einstellungen. Modi: automatisch ausblenden, immer sichtbar, nie
- **Robust:** Auto-Reload bei Ladefehlern (5 s → 10 s → … → max. 60 s), bei HTTP 5xx und wenn das WLAN zurückkommt; beide Seiten laden neu, wenn das Display mindestens 1 Minute aus war (abschaltbar); optional periodischer Reload; abgestürzte Renderer werden neu aufgebaut statt die App zu crashen
- Optional pro Seite: selbstsignierte Zertifikate akzeptieren, HTTP-Basic-Auth, Desktop-Ansicht, Zoom, Textgröße
- Einstellungen auf Deutsch, optional mit **PIN**; Konfiguration als JSON exportieren/importieren
- **Home-Taste führt zu DuoView**, obwohl Fire OS keinen fremden Launcher zulässt (über eine Bedienungshilfe, siehe unten)
- **Schnellzugriff** ganz oben in den Einstellungen: [Obtainium](https://github.com/ImranR98/Obtainium) öffnen, z. B. für App-Updates
- **Ausbruch:** Fire-Launcher öffnen, Android-Einstellungen, App beenden
- Startet nach dem Booten von selbst (abschaltbar)

## Installieren

Fertige, signierte APK: unter [Releases](../../releases) die neueste `duoview-x.y.z.apk` herunterladen.

```bash
adb install -r duoview-1.0.0.apk
```

> Release- und Debug-APK sind unterschiedlich signiert. Wer von der einen zur anderen wechselt, muss vorher deinstallieren: `adb uninstall de.techkev.duoview`.

> Bis Version 1.0.1 hieß das Paket `app.duoview`. Die neue Version wird daneben als eigene App installiert. Vorher in der alten Version die Konfiguration exportieren, danach die alte App entfernen (`adb uninstall app.duoview`) und in der neuen importieren.

### Home-Taste zu DuoView

Fire OS lässt keinen fremden Standard-Launcher zu und ignoriert auch `cmd package set-home-activity`. Die Home-Taste öffnet immer den Fire-Launcher. DuoView bringt deshalb eine Bedienungshilfe mit, die bemerkt, wann der Fire-Launcher erscheint, und dann DuoView wieder nach vorne holt. Im Fire-Launcher sucht sie nur das DuoView-Symbol, andere Apps wertet sie nicht aus.

Einschalten per adb (einmalig, bleibt auch nach Updates und Neustarts aktiv):

```bash
adb shell settings put secure enabled_accessibility_services de.techkev.duoview/.HomeRedirectService
adb shell settings put secure accessibility_enabled 1
```

**Nach dem Update von 1.2.0 oder älter** braucht die Bedienungshilfe neue Rechte (Symbol im Fire-Launcher lesen). Android übernimmt sie erst, wenn der Dienst neu gebunden wird. Denselben Wert nochmal zu setzen reicht dafür nicht, erst auf `null` und dann zurück:

```bash
adb shell settings put secure enabled_accessibility_services null
adb shell settings put secure enabled_accessibility_services de.techkev.duoview/.HomeRedirectService
```

Prüfen: `adb shell dumpsys accessibility | grep -i duoview` muss `capabilities=1` zeigen. Ohne adb geht es auch am Tablet: Bedienungshilfe einmal aus- und wieder einschalten.

Oder auf dem Tablet: DuoView-Einstellungen → Startbildschirm → **Home-Taste übernehmen** → in den Bedienungshilfen „DuoView als Startbildschirm“ einschalten. Der Eintrag in den DuoView-Einstellungen zeigt an, ob die Bedienungshilfe aktiv ist.

Nach einem Druck auf Home lässt Android Apps erst nach 5 s wieder eine Ansicht öffnen. Ausgenommen ist der Launcher selbst. Deshalb tippt die Bedienungshilfe im Fire-Launcher das DuoView-Symbol an, und DuoView erscheint sofort. Dafür muss das **DuoView-Symbol auf der ersten Seite des Fire-Startbildschirms** liegen. Gemessen am Fire HD 8: rund 0,5 s von Home bis DuoView. Findet die Bedienungshilfe kein Symbol, kommt DuoView nach 5 s; ab 1 s deckt dann „DuoView wird geöffnet …“ den Fire-Launcher ab. Nach dem Einschalten des Tablets kommt DuoView ohne diese Wartezeit, dafür sorgen Bedienungshilfe und Boot-Receiver.

#### Sofort statt nach 5 s: Fire-Launcher abschalten

Die 5 s Wartezeit setzt Android selbst nach jedem Druck auf Home. Umgehen lässt sie sich nur, wenn DuoView der einzige Startbildschirm ist. Dafür den Fire-Launcher per adb abschalten:

```bash
adb shell pm disable-user --user 0 com.amazon.firelauncher
```

Danach öffnet Home sofort DuoView. Bietet Android beim ersten Druck auf Home eine Auswahl an, DuoView mit „Immer“ wählen. Die Bedienungshilfe kann an bleiben, sie hat dann nichts mehr zu tun.

Folgen: Der Fire-Launcher ist weg, bis er wieder eingeschaltet wird. „Fire-Launcher öffnen“ in den Einstellungen zeigt dann nur den Befehl dafür an. Andere Apps und die Android-Einstellungen sind weiter über die DuoView-Einstellungen erreichbar (Schnellzugriff, System / Ausbruch). Vor dem Deinstallieren von DuoView den Fire-Launcher wieder einschalten, sonst hat das Tablet keinen Startbildschirm:

```bash
adb shell pm enable com.amazon.firelauncher
```

Lehnt Fire OS das Abschalten ab („Cannot disable …“), bleibt es bei der Bedienungshilfe mit 5 s Wartezeit.

### Zurück zum Fire-Launcher

- **Einmalig:** Einstellungen → System / Ausbruch → **Fire-Launcher öffnen**. Die Home-Taste bleibt dann beim Fire-Launcher, bis DuoView wieder geöffnet wird (App-Symbol).
- **Dauerhaft:** Einstellungen → Startbildschirm → **Home-Taste zu DuoView umleiten** ausschalten, oder die Bedienungshilfe abschalten:

```bash
adb shell settings delete secure enabled_accessibility_services
```

DuoView deaktiviert oder versteckt den Fire-Launcher nie.

## Notausgang

**5× schnell (innerhalb von 3 s) oben rechts in die Ecke tippen** öffnet die Einstellungen. Das funktioniert immer, auch wenn die Werkzeugleiste auf „nie“ steht.

PIN vergessen? `adb shell pm clear de.techkev.duoview` setzt die App komplett zurück, alle Einstellungen gehen dabei verloren.

## Bauen

Voraussetzungen: JDK 17+, Android-SDK (Platform 36). Pfad in `local.properties` (`sdk.dir=…`) oder `ANDROID_HOME`.

```bash
./gradlew test assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

Release-Build lokal (Keystore über Umgebungsvariablen):

```bash
DUOVIEW_KEYSTORE_PATH=… DUOVIEW_KEYSTORE_PASSWORD=… DUOVIEW_KEY_ALIAS=… DUOVIEW_KEY_PASSWORD=… \
DUOVIEW_VERSION_NAME=1.0.0 ./gradlew assembleRelease
```

GitHub Actions baut bei jedem Push Tests und Debug-APK (als Artefakt). Bei einem Tag `v*` entsteht zusätzlich eine signierte Release-APK als GitHub-Release. Dafür braucht es die Secrets `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` und `ANDROID_KEY_PASSWORD`.

### Aufbau

| Pfad | Inhalt |
|---|---|
| `logic/` | Reine Logik mit Unit-Tests: Teilungsrechnung, URL-Prüfung, Backoff, Eckentipp-Erkennung, Ziehen-zum-Neuladen-Geste, PIN-Hash, Desktop-UA |
| `config/` | `ConfigSchema` (Schlüssel, Typen, Defaults), `ConfigJson` (Export/Import, getestet), `Config` (SharedPreferences) |
| `ui/` | `SplitLayout` + `DividerView` (Balken), `PaneView` (WebView, Leiste, Fehler/Retry), `NetworkWatcher` |
| `settings/` | Einstellungsseite (`PreferenceFragmentCompat`) mit PIN-Sperre |
| `MainActivity`, `BootReceiver` | Hauptansicht mit Leiste (Datum, Akku, Uhrzeit) und Autostart |
| `HomeRedirectService` | Bedienungshilfe, die nach der Home-Taste DuoView statt des Fire-Launchers zeigt |

Fehlersuche auf dem Gerät: Die Debug-APK erlaubt Remote-Debugging der WebViews über `chrome://inspect` am PC (Tablet per USB mit adb).

## Checkliste für den Test auf dem Tablet

1. **Erster Start:** Einstellungen öffnen sich automatisch. Beide Adressen und Beschriftungen eintragen, zurück: Beide Seiten laden nebeneinander, ohne Status- und Navigationsleiste.
2. **Balken:** Ziehen ändert die Teilung (beim Loslassen), Doppeltipp setzt 50/50. Nach App-Neustart bleibt die Teilung erhalten. Optional „Live-Ziehen“ ausprobieren und schauen, ob es ruckelt.
3. **Werkzeugleiste:** Griff unten links bzw. rechts antippen. Zurück/Vor, Neu laden, Startseite und Zoom −/+ funktionieren. Die Leiste blendet sich nach 5 s aus. Griff an eine andere Stelle ziehen: Er bleibt dort, auch nach einem Neustart der App.
4. **Ziehen zum Neuladen:** Seite ganz oben nach unten ziehen, bis der Kreis blau wird, loslassen → die Seite lädt neu. Ist die Seite nach unten gescrollt, scrollt Ziehen nur zurück und lädt nicht neu.
5. **Leiste oben:** zeigt Datum, Akkustand und Uhrzeit. Ladekabel ab- und anstecken: Das Akkusymbol wechselt zwischen normal und Blitz. Abschaltbar unter Layout.
6. **Live-Daten:** Beide Seiten bleiben über längere Zeit (Stunden) aktuell, die WebSockets laufen weiter. Display mit der Ein-/Aus-Taste für mindestens 1 Minute ausschalten, wieder ein: Beide Seiten laden neu und zeigen aktuelle Daten. Kurz aus und gleich wieder an lädt nicht neu.
7. **WLAN aus/an:** WLAN ausschalten, eine Seite neu laden → Fehler-Overlay mit Countdown. WLAN an → die Seite lädt sofort von selbst.
8. **Server-Neustart:** Planer- oder Waage-Server neu starten → Overlay → die Seite kommt automatisch zurück. Lädt die Seite nach dem Neustart nicht neu, „Regelmäßig neu laden“ aktivieren.
9. **Neustart des Tablets:** DuoView startet von selbst, mit und ohne Bedienungshilfe.
10. **Home-Taste** (Bedienungshilfe an): Der Fire-Launcher blitzt kurz auf, nach rund 0,5 s ist DuoView wieder da, ohne „DuoView wird geöffnet …“. Offene Einstellungen schließen sich.
11. **Zurück-Taste:** navigiert in der zuletzt berührten Seite zurück und verlässt die App nie.
12. **Ausbruch:** Notausgang-Geste → Einstellungen → „Fire-Launcher öffnen“: Home bleibt beim Fire-Launcher. DuoView übers App-Symbol öffnen: Home führt wieder zu DuoView. PIN setzen, Einstellungen erneut öffnen → PIN wird abgefragt.
13. **Export/Import:** Konfiguration exportieren, eine Adresse ändern, wieder importieren.
