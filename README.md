# Edytor ograniczeń skrętu dla JOSM

Wtyczka do tworzenia relacji zakazów i nakazów skrętu oraz zakazu zawracania dla pojedynczego węzła skrzyżowania. Wymaga JOSM 19613 lub nowszego i Javy 11 lub nowszej.

## Instalacja i użycie

1. Skopiuj plik JAR do katalogu wtyczek JOSM, zwykle `~/.local/share/JOSM/plugins/`.
2. W otwartym JOSM przejdź do **Ustawienia → Wtyczki**, znajdź `restrictionseditor`, zaznacz wtyczkę i zatwierdź ustawienia. Wtyczka zostanie wczytana bez restartu.
3. Pobierz dane skrzyżowania i zaznacz dokładnie jeden wspólny węzeł dróg.
4. Wybierz **Narzędzia → Edytor ograniczeń skrętu**. Akcję można także dodać do paska narzędzi przez jego ustawienia. Jest dostępna po zaznaczeniu pojedynczego węzła łączącego co najmniej dwie drogi na edytowalnej warstwie.
5. Kliknij niebieską strzałkę wjazdu i pomarańczową strzałkę wyjazdu na schemacie. Wybierz rodzaj ograniczenia i kliknij **Dodaj ograniczenie**. W razie potrzeby wybrane drogi zostaną podzielone w węźle przy użyciu mechanizmu JOSM. Podział i dodanie relacji można cofnąć razem w JOSM.

![Animacja przedstawiająca edycję ograniczeń skrętu na skrzyżowaniu w JOSM](./demo.gif)

Schemat pokazuje kierunki pierwszych odcinków dróg wychodzących z węzła. Dostępne strzałki uwzględniają kierunek ruchu; po najechaniu na strzałkę pojawia się nazwa drogi. Wybrane drogi są podświetlone: niebieska oznacza wjazd, pomarańczowa wyjazd, a fioletowa oba kierunki.

Lista rodzajów ograniczeń pokazuje odpowiadające im znaki. Nakaz oznacza, że z wybranej drogi wjazdowej dozwolony jest tylko wybrany wyjazd.

Lista obok schematu pokazuje pobrane relacje ograniczeń z wybranym węzłem jako `via`. Po zaznaczeniu relacji przycisk **Edytuj** otwiera standardowy edytor relacji JOSM, a **Usuń** usuwa ją po potwierdzeniu. Zmiany można cofnąć w JOSM. Usuwanie relacji będącej członkiem innej relacji jest zablokowane.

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
- Rodzaj manewru wybiera użytkownik; wtyczka nie wyznacza go z geometrii. Sprawdź zgodność z oznakowaniem i istniejącymi relacjami, zwłaszcza gdy nie wszystkie dane zostały pobrane.
- Wczytane identyczne ograniczenia są wykrywane. Lista obejmuje ograniczenia z wybranym węzłem w roli `via`, a nie ograniczenia z drogą `via`.
- Przed wysłaniem zmian uruchom walidator JOSM i sprawdź relację.
