package org.openstreetmap.josm.plugins.restrictionseditor;

import java.io.File;
import org.openstreetmap.josm.tools.I18n;

public final class TranslationTest {
    public static void main(String[] args) {
        I18n.init();
        I18n.set("pl");
        I18n.addTexts(new File("dist/restrictionseditor.jar"));
        check("Add restriction", "Dodaj ograniczenie");
        check("Turn restriction editor", "Edytor ograniczeń skrętu");
        check("Exception present. Right-click to edit the relation.",
            "Ograniczenie ma wyjątek. Kliknij prawym przyciskiem, aby edytować relację.");
        check("Cannot split the road at this node.", "Nie można podzielić drogi w tym węźle.");
        if (!"Wjazd: Main Street".equals(I18n.tr("Incoming: {0}", "Main Street"))) {
            throw new AssertionError("Polish formatted translation was not loaded");
        }
        I18n.set("en");
        check("Add restriction", "Add restriction");
        check("Turn restriction editor", "Turn restriction editor");
        check("Exception present. Right-click to edit the relation.",
            "Exception present. Right-click to edit the relation.");
        check("Cannot split the road at this node.", "Cannot split the road at this node.");
        if (!"Incoming: Main Street".equals(I18n.tr("Incoming: {0}", "Main Street"))) {
            throw new AssertionError("English formatted text was not used");
        }
    }

    private static void check(String original, String expected) {
        String actual = I18n.tr(original);
        if (!expected.equals(actual)) throw new AssertionError(original + ": " + actual);
    }

    private TranslationTest() { }
}