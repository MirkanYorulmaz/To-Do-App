# Todo

Android-App zum schnellen Eintragen von Todos, in der App oder direkt über ein Homescreen-Widget.

- **Schnelleingabe:** Das Eingabefeld liegt auf jeder Seite unten am Daumen. Text eintippen, fertig: Vorausgewählt sind Zeit, Vorlauf und Vibration des letzten neuen Todos, anfangs eine Stunde ab jetzt. Oder eine andere Zeit antippen (15 Min., 1 Std., heute Abend, morgen, nächster Montag) oder eine beliebige Dauer wie „2 Std. 47 Min.“ eingeben.
- **Zeit im Satz:** „Müll jeden Dienstag 18 Uhr“ oder „Pizza in 20 Min“ genügt: Die App erkennt Termin und Wiederholung beim Tippen und Einsprechen, hebt sie hervor und nimmt sie beim Speichern aus dem Text. Ein Tipp auf das Kreuz lässt den Text, wie er ist.
- **Einsprechen:** Mikrofon in der App oder im Widget antippen; der gesprochene Text wird zum Todo (über die Spracherkennung des Handys).
- **Eigener Timer:** übersichtlich in Reitern für Wann, Wiederholen, Erinnern und Notiz: Datum, Uhrzeit minutengenau, Wiederholung (alle n Minuten, Stunden, Tage, Wochen, Monate oder Jahre, Wochentage), Ende und beliebiger Vorlauf der Erinnerung.
- **Haus & Auto:** Wartungen wie TÜV, Filterwechsel oder Heizung entlüften mit fast 90 nach Gruppen sortierten Vorschlägen, Abstand ab Erledigung oder festem Termin, Erinnerung und Verlauf. In der Liste „Offen“ erscheinen sie erst, wenn sie bald fällig sind.
- **Kalender:** Monatsübersicht mit Todos, Wiederholungen und Wartungen; ein Tipp auf einen Tag zeigt die Einträge und trägt dort neue ein.
- **Vorlagen:** für schnelle Notizen und für wiederkehrende Todos. Je Vorlage einstellbar, ob ein Tipp sofort anlegt oder erst die Eingabe öffnet.
- **Widgets:** „Eine Zeile“ (4×1) und „Mehrere Zeilen“ (ab 4×2, in der Höhe veränderbar), beide über die volle Breite. „Haus & Auto“ zeigt Wartungen und trägt neue ein, von 4×1 bis 4×4.
- **Erinnerungen:** mit „Erledigt“, „+10 Min.“ und „+1 Std.“ direkt in der Benachrichtigung. Ob das Handy dabei vibriert, ist je Todo einstellbar, mit einem Standard für alle.
- **Aussehen:** sechs Themes (Klar, Wald, Meer, Abendrot, Beere, Nacht) oder die Farben des Hintergrundbilds, hell, dunkel oder wie das System. Die Widgets übernehmen das Thema ab Android 12.
- **Größe:** Sehr klein, Klein, Mittel oder Groß, für Listen, Widgets und Eingabe zugleich. Bei „Sehr klein“ steht jedes Todo in einer Zeile.
- **Sicherung:** in eine Datei, auf Wunsch mit Passwort verschlüsselt (AES-256-GCM, Schlüssel per PBKDF2), oder täglich automatisch in einen gewählten Ordner. Wiederherstellen ergänzt oder ersetzt den Bestand.

Benötigt Android 9 oder neuer.

## Daten

Die App hat keine Internet-Berechtigung und speichert Todos und Vorlagen nur lokal auf dem Gerät. Zwei Funktionen von Android können Daten trotzdem weitergeben:

- **Android-Sicherung:** Ist sie eingeschaltet, kann Android die App-Daten im eigenen Google-Konto sichern, aber nur, wenn sie dabei mit der Bildschirmsperre verschlüsselt werden.
- **Einsprechen:** Die Aufnahme verarbeitet die Spracherkennung des Handys, je nach Anbieter und Einstellung auch online. Die App selbst erhält nur den Text.

## Installieren

Unter [Releases](../../releases/latest) die Datei `todo-app.apk` auf dem Handy öffnen. Updates werden einfach darüber installiert, die Daten bleiben erhalten.

## Entwickeln

```
./gradlew testDebugUnitTest lintDebug assembleRelease
```

Jeder Push auf `main` baut die App und veröffentlicht ein Release, wenn auch der Gerätetest grün ist. Er prüft App, Widgets und Benachrichtigung auf einem Emulator und lässt sich für jeden Branch von Hand starten.

## Signatur

Der Schlüssel liegt nur als GitHub-Secret `SIGNING_KEY` vor (`Passwort:Base64 des PKCS12-Schlüssels`) und darf nie eingecheckt werden. Ohne das Secret entsteht auf `main` kein Release.

`app/signing-lineage` ist öffentlich und enthält nur Zertifikate: Es weist den neuen Schlüssel als Nachfolger des alten aus, damit sich Updates über ältere Versionen installieren lassen.
