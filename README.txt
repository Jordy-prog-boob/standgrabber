STAND GRABBER  (Fabric, Minecraft 26.3, nur Client)

JAR ERZEUGEN (ohne etwas zu installieren):
1. Auf github.com einloggen -> "New repository" -> Namen vergeben -> erstellen.
2. "uploading an existing file" anklicken und ALLE Dateien/Ordner aus diesem ZIP hineinziehen
   (wichtig: auch der versteckte Ordner .github muss mit hoch). Commit klicken.
3. Oben auf "Actions" -> den laufenden Workflow "build" öffnen, warten bis er grün ist.
4. Unten bei "Artifacts" standgrabber-jar herunterladen, ZIP entpacken.
5. standgrabber-1.0.0.jar in den mods-Ordner legen. Fabric API muss auch drin sein.

BENUTZUNG:
- Taste K = an/aus (Steuerung -> "Stand Grabber"). Meldung über der Hotbar.
- Haupthand leer lassen und mindestens einen freien Slot im Inventar (nicht Hotbar) haben.
- Elytren (Brust) und Drachenköpfe (Kopf) werden von Rüstungsständern in Reichweite genommen,
  auch durch Wände. Reichweite ist die normale Spiel-Reichweite (ca. 4 Blöcke).
