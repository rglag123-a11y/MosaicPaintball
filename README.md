# PaintballPlus

Profesjonalny plugin Paintball na Paper/Spigot 1.21.x.

- Autor: przek0nanie_
- Wszelkie prawa zastrzeżone.
- Java: 21
- Build: Maven

## Kompilacja

Windows: uruchom `build.bat`.

Ręcznie:

```bash
mvn clean package
```

Gotowy plik `.jar` będzie w katalogu `target/`.

## Podstawowa konfiguracja areny

1. `/paintball wyznaczarene` — otrzymasz kijek; lewy klik ustawia punkt 1, prawy klik punkt 2. Po zaznaczeniu wpisz ponownie `/paintball wyznaczarene`, aby zapisać arenę.
2. `/paintball wyznaczdruzyne` — otrzymasz kijek do strefy startowej. Po zaznaczeniu wpisz `/paintball wyznaczdruzyne <czerwona|zielona|żółta|niebieska>`.
3. Stań na spawnie drużyny i użyj `/paintball wyznaczspawndruzyny <drużyna>`. Każda drużyna musi mieć 4 spawny.
4. Gracze dołączają przez `/paintball dolacz` i wybierają drużynę w GUI.
5. Start: `/paintball start`.
6. Stop: `/paintball stop`.

Dane areny, stref, spawnów i awaryjne kopie ekwipunków są zapisywane w plikach YAML w folderze pluginu.
