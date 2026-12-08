# Edytor ograniczeń skrętu dla JOSM

Prototyp wtyczki do tworzenia relacji zakazów i nakazów skrętu oraz zakazu zawracania dla pojedynczego węzła skrzyżowania. Wymaga JOSM 19613 lub nowszego i Javy 11 lub nowszej.

## Budowanie i testy

Potrzebne jest JDK z poleceniami `javac` i `jar` oraz plik JOSM. Domyślna ścieżka to `/usr/share/josm/josm.jar`; dla innej instalacji ustaw zmienną `JOSM_JAR`.

```sh
sh build.sh
sh test.sh
```

Wynikiem jest `dist/restrictionseditor.jar`.

## Instalacja i użycie

1. Skopiuj plik JAR do katalogu wtyczek JOSM, zwykle `~/.local/share/JOSM/plugins/`.
2. W otwartym JOSM przejdź do **Ustawienia → Wtyczki**, znajdź `restrictionseditor`, zaznacz wtyczkę i zatwierdź ustawienia. Wtyczka zostanie wczytana bez restartu.
3. Pobierz dane skrzyżowania i zaznacz dokładnie jeden wspólny węzeł dróg.
4. Wybierz **Narzędzia → Edytor ograniczeń skrętu**. Akcję można także dodać do paska narzędzi przez jego ustawienia. Jest dostępna po zaznaczeniu pojedynczego węzła łączącego co najmniej dwie drogi na edytowalnej warstwie.
5. Kliknij niebieską strzałkę wjazdu i pomarańczową strzałkę wyjazdu na schemacie. Wybierz rodzaj ograniczenia i kliknij **Dodaj ograniczenie**. W razie potrzeby wybrane drogi zostaną podzielone w węźle przy użyciu mechanizmu JOSM. Podział i dodanie relacji można cofnąć razem w JOSM.

Schemat pokazuje kierunki pierwszych odcinków dróg wychodzących z węzła. Dostępne strzałki uwzględniają kierunek ruchu; po najechaniu na strzałkę pojawia się nazwa drogi. Wybrane drogi są podświetlone: niebieska oznacza wjazd, pomarańczowa wyjazd, a fioletowa oba kierunki.

Lista rodzajów ograniczeń pokazuje odpowiadające im znaki. Nakaz oznacza, że z wybranej drogi wjazdowej dozwolony jest tylko wybrany wyjazd.

Lista obok schematu pokazuje pobrane relacje ograniczeń z wybranym węzłem jako `via`. Po zaznaczeniu relacji przycisk **Edytuj** otwiera standardowy edytor relacji JOSM, a **Usuń** usuwa ją po potwierdzeniu. Zmiany można cofnąć w JOSM. Usuwanie relacji będącej członkiem innej relacji jest zablokowane.

Jeśli starsza wersja wtyczki jest już załadowana, samo zastąpienie jej pliku JAR nie podmieni kodu w działającym JOSM. Aby użyć nowej wersji, uruchom JOSM ponownie.

Test okna można uruchomić na wirtualnym ekranie po `sh test.sh`:

```sh
xvfb-run -a java -cp "${JOSM_JAR:-/usr/share/josm/josm.jar}:build/classes:build/test-classes" org.openstreetmap.josm.plugins.restrictionseditor.RestrictionDialogTest
xvfb-run -a java -cp "${JOSM_JAR:-/usr/share/josm/josm.jar}:build/classes:build/test-classes" org.openstreetmap.josm.plugins.restrictionseditor.RestrictionListTest
xvfb-run -a java -cp "${JOSM_JAR:-/usr/share/josm/josm.jar}:build/classes:build/test-classes" org.openstreetmap.josm.plugins.restrictionseditor.RestrictionsEditorActionTest
```

## Ograniczenia prototypu

- Nowe ograniczenia mają jeden węzeł `via`. Nie są obsługiwane drogi zamknięte ani drogi przechodzące przez ten sam węzeł wielokrotnie. Gdy nie można bezpiecznie określić zmian istniejących relacji, podział jest przerywany; może być konieczne pobranie danych lub ręczne poprawienie relacji.
- Kierunek `oneway` jest uwzględniany, ale inne ograniczenia dostępu, warunki czasowe i wyjątki dla pojazdów nie są interpretowane.
- Rodzaj manewru wybiera użytkownik; wtyczka nie wyznacza go z geometrii. Sprawdź zgodność z oznakowaniem i istniejącymi relacjami, zwłaszcza gdy nie wszystkie dane zostały pobrane.
- Wczytane identyczne ograniczenia są wykrywane. Lista obejmuje ograniczenia z wybranym węzłem w roli `via`, a nie ograniczenia z drogą `via`.
- Przed wysłaniem zmian uruchom walidator JOSM i sprawdź relację.