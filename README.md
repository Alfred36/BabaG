# Custom Images (Fabric, Minecraft 26.4)

Eigene PNG/JPG-Bilder als Karten, Bilderrahmen-Bilder und Gemälde.

## Benutzung
1. Bilder (PNG/JPG, max. 8 MB, max. 4096x4096) in `config/customimages/` legen
   (bei einem Server: Ordner des **Servers**, bei Singleplayer: eigener config-Ordner).
2. Rezepte (formlos): Gemälde + Papier = Eigenes Gemälde, leere Karte + Papier = Eigene Karte.
3. Item in der Hand rechtsklicken -> Import-GUI -> Bild wählen -> Übernehmen.
   - Eigene Karte: wird zu einer normalen, gesperrten Vanilla-Karte (oder Rahmenbild).
   - Eigenes Gemälde: Größe 1x1 bis 4x4 Karten wählen, dann an eine Wand klicken
     (angeklickte Stelle = unten links). Es werden unsichtbare Item-Rahmen mit Karten gehängt.
4. Neue Bilder: in der GUI auf "Neu laden" klicken.

## Build
`./gradlew build` -> `build/libs/customimages-1.0.0.jar`
(die Datei ohne `-sources`). Mod muss auf Client UND Server installiert sein.
