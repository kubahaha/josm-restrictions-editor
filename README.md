# Edytor ograniczeń skrętu dla JOSM

Wtyczka do tworzenia relacji zakazów i nakazów skrętu oraz zakazu zawracania dla pojedynczego węzła skrzyżowania. Wymaga JOSM 19613 lub nowszego i Javy 11 lub nowszej.

## Instalacja i użycie

1. Skopiuj plik JAR do katalogu wtyczek JOSM, zwykle `~/.local/share/JOSM/plugins/`.
2. W otwartym JOSM przejdź do **Ustawienia → Wtyczki**, znajdź `restrictionseditor`, zaznacz wtyczkę i zatwierdź ustawienia. Wtyczka zostanie wczytana bez restartu.
3. Pobierz dane skrzyżowania i zaznacz dokładnie jeden wspólny węzeł dróg.
4. Wybierz **Narzędzia → Edytor ograniczeń skrętu**. Akcję można także dodać do paska narzędzi przez jego ustawienia. Jest dostępna po zaznaczeniu pojedynczego węzła łączącego co najmniej dwie drogi na edytowalnej warstwie.
5. Wybierz drogę wjazdową numerowanym przyciskiem na schemacie. Kliknij znak zakazu przy wybranej drodze wyjazdowej albo przycisk zakazu zawracania obok środka skrzyżowania. W razie potrzeby wybrane drogi zostaną podzielone w węźle przy użyciu mechanizmu JOSM. Podział i dodanie relacji można cofnąć razem w JOSM.

Schemat pokazuje kierunki pierwszych odcinków dróg wychodzących z węzła. Przyciski uwzględniają kierunek ruchu; po najechaniu pojawia się nazwa drogi. Wybrany wjazd jest podświetlony na niebiesko, a jego identyfikator prowadzi do strony drogi w OpenStreetMap, jeśli droga została już wysłana. Po wyborze wjazdu istniejące ograniczenia są pokazane kolorowymi znakami, a możliwe nowe ograniczenia czarno-białymi. Kliknięcie istniejącego ograniczenia usuwa relację bez dodatkowego potwierdzenia; można to cofnąć w JOSM. Przycisk zawracania pojawia się po wybraniu wjazdu i jest dostępny, gdy wybranym ramieniem można również wyjechać.

Rodzaj nowego zakazu skrętu jest wyznaczany z geometrii pierwszych odcinków. Aby zmienić propozycję, kliknij nieaktywny znak prawym przyciskiem i wybierz właściwy rodzaj; następnie kliknij znak, aby dodać ograniczenie. Sam wybór rodzaju nie zmienia danych. Istniejące nakazy są oznaczone własnymi znakami. Kliknięcie prawym przyciskiem aktywnego znaku pozwala otworzyć standardowy edytor relacji JOSM. Przy kilku ograniczeniach dla jednego przejazdu przed usunięciem należy wybrać relację. Warunki i inne tagi są widoczne w podpowiedzi.

Wykrzyknik przy znaku oznacza, że co najmniej jedna przypisana relacja ma niepusty tag `except`, na przykład wyjątek dla autobusów. Szczegóły są widoczne w podpowiedzi oraz w edytorze relacji dostępnym pod prawym przyciskiem myszy. Wtyczka nie interpretuje tych wyjątków ani nie edytuje ich samodzielnie.

Relacje, których nie można jednoznacznie przypisać do ramion, są oznaczone znakiem zapytania; kliknięcie otwiera edytor relacji zamiast usuwać dane. Usuwanie relacji będącej członkiem innej relacji jest zablokowane.

![](./demo.gif)

Jeśli starsza wersja wtyczki jest już załadowana, samo zastąpienie jej pliku JAR nie podmieni kodu w działającym JOSM. Aby użyć nowej wersji, uruchom JOSM ponownie.

## Budowanie i testy

Potrzebne jest JDK z poleceniami `javac` i `jar` oraz plik JOSM. Domyślna ścieżka to `/usr/share/josm/josm.jar`; dla innej instalacji ustaw zmienną `JOSM_JAR`.

```sh
sh build.sh
sh test.sh
```

Wynikiem jest `dist/restrictionseditor.jar`.

## Tłumaczenia

Wtyczka używa języka ustawionego w JOSM. Dostępne są polski i angielski; brakujące tłumaczenia są wyświetlane po angielsku, a część wspólnych napisów może być tłumaczona przez sam JOSM. Po zmianie języka uruchom JOSM ponownie.

Polskie tłumaczenia znajdują się w `po/pl.po`. Po ich zmianie należy ponownie wygenerować oba pliki w `resources/data` oficjalnym skryptem [i18n.pl](https://josm.openstreetmap.de/browser/osm/applications/editors/josm/i18n/i18n.pl) JOSM. Skrypt wymaga Perla i modułu `Term::ReadKey`:

```sh
perl /ścieżka/do/i18n.pl --basedir=resources/data po/*.po
sh test.sh
```

Pliki `en.lang` i `pl.lang` muszą być generowane razem. Gotowe zasoby są dołączone do projektu, więc zwykłe budowanie nie wymaga Perla ani dostępu do internetu. Aby dodać kolejny język, utwórz odpowiedni plik `.po` i wygeneruj wszystkie pliki `.lang` ponownie.

## Ograniczenia

- Nowe ograniczenia mają jeden węzeł `via`. Nie są obsługiwane drogi zamknięte ani drogi przechodzące przez ten sam węzeł wielokrotnie. Gdy nie można bezpiecznie określić zmian istniejących relacji, podział jest przerywany; może być konieczne pobranie danych lub ręczne poprawienie relacji.
- Kierunek `oneway` jest uwzględniany, ale inne ograniczenia dostępu, warunki czasowe i wyjątki dla pojazdów nie są interpretowane.
- Rodzaj manewru jest szacowany na podstawie geometrii przy węźle i może wymagać poprawienia, zwłaszcza na nietypowych skrzyżowaniach. Sprawdź zgodność z oznakowaniem i istniejącymi relacjami, zwłaszcza gdy nie wszystkie dane zostały pobrane.
- Schemat pokazuje pobrane ograniczenia z wybranym węzłem `via` i rozpoznawalnymi drogami `from` i `to`, nie ograniczenia z drogą `via`. Wyświetlenie nakazu przy dozwolonym wyjeździe nie oznacza osobnych zakazów przy pozostałych wyjazdach.
- Przed wysłaniem zmian uruchom walidator JOSM i sprawdź relację.
