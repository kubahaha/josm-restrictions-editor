package org.openstreetmap.josm.plugins.restrictionseditor;

import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Arrays;
import javax.swing.JComboBox;
import javax.swing.JButton;
import javax.swing.Icon;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import org.openstreetmap.josm.data.Preferences;
import org.openstreetmap.josm.data.UndoRedoHandler;
import org.openstreetmap.josm.data.coor.LatLon;
import org.openstreetmap.josm.data.osm.DataSet;
import org.openstreetmap.josm.data.osm.Node;
import org.openstreetmap.josm.data.osm.Relation;
import org.openstreetmap.josm.data.osm.Way;
import org.openstreetmap.josm.spi.preferences.Config;
import org.openstreetmap.josm.tools.I18n;

public final class RestrictionDialogTest {
    private static int comboCount(Container container) {
        int count = 0;
        for (Component component : container.getComponents()) {
            if (component instanceof JComboBox) count++;
            if (component instanceof Container) count += comboCount((Container) component);
        }
        return count;
    }

    private static JComboBox<?> combo(Container container) {
        for (Component component : container.getComponents()) {
            if (component instanceof JComboBox) return (JComboBox<?>) component;
            if (component instanceof Container) {
                JComboBox<?> found = combo((Container) component);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static <T> void checkIcons(JComboBox<T> combo) {
        if (combo.getItemCount() != 7) throw new AssertionError("Expected four prohibitions and three mandatory turns");
        JList<T> list = new JList<>();
        for (int index = 0; index < combo.getItemCount(); index++) {
            Component rendered = combo.getRenderer().getListCellRendererComponent(list, combo.getItemAt(index), index, false, false);
            if (!(rendered instanceof JLabel) || ((JLabel) rendered).getIcon() == null
                    || ((JLabel) rendered).getIcon().getIconWidth() <= 0
                    || !((JLabel) rendered).getText().equals(combo.getItemAt(index).toString()))
                throw new AssertionError("Every restriction must display its label and icon");
            Icon icon = ((JLabel) rendered).getIcon();
            BufferedImage image = new BufferedImage(icon.getIconWidth(), icon.getIconHeight(), BufferedImage.TYPE_INT_ARGB);
            Graphics2D graphics = image.createGraphics();
            icon.paintIcon(null, graphics, 0, 0);
            graphics.dispose();
            boolean expectedColor = false;
            for (int x = 0; x < image.getWidth(); x++) {
                for (int y = 0; y < image.getHeight(); y++) {
                    int pixel = image.getRGB(x, y);
                    int red = (pixel >> 16) & 255;
                    int green = (pixel >> 8) & 255;
                    int blue = pixel & 255;
                    if ((pixel >>> 24) > 128 && (index < 4
                            ? red > 130 && red > green * 1.5 && red > blue * 1.5
                            : blue > 80 && blue > red * 1.5 && blue > green * 1.2)) expectedColor = true;
                }
            }
            if (!expectedColor) throw new AssertionError("Incorrect sign color for " + combo.getItemAt(index));
        }
        Component selected = combo.getRenderer().getListCellRendererComponent(list, combo.getItemAt(combo.getSelectedIndex()), -1, false, false);
        if (!(selected instanceof JLabel) || ((JLabel) selected).getIcon() == null)
            throw new AssertionError("Selected restriction must display its icon");
    }

    private static JButton button(Container container, String name) {
        for (Component component : container.getComponents()) {
            if (component instanceof JButton && name.equals(component.getName())) return (JButton) component;
            if (component instanceof Container) {
                JButton found = button((Container) component, name);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static boolean containsText(Container container, String text) {
        for (Component component : container.getComponents()) {
            if (component instanceof JLabel && ((JLabel) component).getText().contains(text)) return true;
            if (component instanceof Container && containsText((Container) component, text)) return true;
        }
        return false;
    }

    private static JButton command(Container container, String text) {
        for (Component component : container.getComponents()) {
            if (component instanceof JButton && text.equals(((JButton) component).getText())) return (JButton) component;
            if (component instanceof Container) {
                JButton found = command((Container) component, text);
                if (found != null) return found;
            }
        }
        return null;
    }

    public static void main(String[] args) throws Exception {
        try {
            I18n.init();
            I18n.set(args.length == 0 ? "en" : args[0]);
            I18n.addTexts(new File("dist/restrictionseditor.jar"));
            runTests();
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.exit(1);
        }
        System.exit(0);
    }

    private static void runTests() throws Exception {
        Config.setPreferencesInstance(new Preferences());
        Node via = new Node(new LatLon(52, 21));
        Node west = new Node(new LatLon(52, 20.999));
        Node north = new Node(new LatLon(52.001, 21));
        Way first = new Way();
        first.setNodes(Arrays.asList(west, via));
        first.put("highway", "residential");
        first.put("oneway", "yes");
        Way second = new Way();
        second.setNodes(Arrays.asList(via, north));
        second.put("highway", "residential");
        DataSet data = new DataSet(via, west, north, first, second);
        SwingUtilities.invokeAndWait(() -> {
            RestrictionDialog dialog = new RestrictionDialog(data, via);
            try {
                dialog.setModal(false);
                dialog.setVisible(true);
                if (!I18n.tr("Turn restriction editor").equals(dialog.getTitle()))
                    throw new AssertionError("Dialog title must use the selected language");
                if (comboCount(dialog) != 1) throw new AssertionError("Only restriction type should be a menu");
                JComboBox<?> kinds = combo(dialog);
                checkIcons(kinds);
                JButton from = button(dialog, "from-" + first.getUniqueId());
                JButton to = button(dialog, "to-" + second.getUniqueId());
                JButton add = command(dialog, I18n.tr("Add restriction"));
                if (from == null || to == null || button(dialog, "to-" + first.getUniqueId()) != null)
                    throw new AssertionError("Expected valid directional arrows only");
                if (!from.isShowing() || !to.isShowing() || from.getWidth() != 32 || to.getWidth() != 32)
                    throw new AssertionError("Arrow controls must be visible and laid out");
                if (add == null || add.isEnabled()) throw new AssertionError("Selection should initially be empty");
                from.doClick();
                if (add.isEnabled()) throw new AssertionError("Both roads must be selected");
                to.doClick();
                if (!add.isEnabled() || !containsText(dialog, "(" + first.getUniqueId() + ")")
                        || !containsText(dialog, "(" + second.getUniqueId() + ")"))
                    throw new AssertionError("Arrow clicks must select the roads");
                boolean[] unexpectedDialog = {false};
                Timer timer = new Timer(250, event -> {
                    for (Window window : Window.getWindows()) {
                        if (window != dialog && window.isShowing()) {
                            unexpectedDialog[0] = true;
                            window.dispose();
                        }
                    }
                });
                timer.start();
                try {
                    add.doClick();
                } finally {
                    timer.stop();
                }
                if (unexpectedDialog[0] || data.getRelations().size() != 1)
                    throw new AssertionError("Adding a restriction must not show a confirmation");
                UndoRedoHandler.getInstance().undo();
                if (data.getRelations().stream().anyMatch(relation -> !relation.isDeleted()))
                    throw new AssertionError("Undo must remove the restriction");
                JButton otherFrom = button(dialog, "from-" + second.getUniqueId());
                otherFrom.doClick();
                if (containsText(dialog, "(" + first.getUniqueId() + ")"))
                    throw new AssertionError("Selecting another arrow must replace the incoming road");
                String[] mandatory = {"only_left_turn", "only_right_turn", "only_straight_on"};
                for (int index = 0; index < mandatory.length; index++) {
                    kinds.setSelectedIndex(index + 4);
                    button(dialog, "from-" + first.getUniqueId()).doClick();
                    button(dialog, "to-" + second.getUniqueId()).doClick();
                    add.doClick();
                    Relation relation = data.getRelations().stream().filter(item -> !item.isDeleted())
                            .findFirst().orElseThrow(() -> new AssertionError("Missing mandatory restriction"));
                    if (!relation.hasTag("type", "restriction") || !relation.hasTag("restriction", mandatory[index])
                            || !relation.getMember(0).getMember().equals(first)
                            || !relation.getMember(1).getMember().equals(via)
                            || !relation.getMember(2).getMember().equals(second)
                            || !RestrictionModel.duplicate(via, first, second, mandatory[index]))
                        throw new AssertionError("Mandatory restriction tags and members");
                    UndoRedoHandler.getInstance().undo();
                    if (RestrictionModel.duplicate(via, first, second, mandatory[index]))
                        throw new AssertionError("Undo must remove mandatory restriction");
                    UndoRedoHandler.getInstance().redo();
                    if (!RestrictionModel.duplicate(via, first, second, mandatory[index]))
                        throw new AssertionError("Redo must restore mandatory restriction");
                    UndoRedoHandler.getInstance().undo();
                }
                BufferedImage image = new BufferedImage(dialog.getWidth(), dialog.getHeight(), BufferedImage.TYPE_INT_ARGB);
                dialog.paint(image.getGraphics());
            } finally {
                dialog.dispose();
            }
            Node splitVia = new Node(new LatLon(52, 21));
            Node splitWest = new Node(new LatLon(52, 20.999));
            Node splitNorth = new Node(new LatLon(52.001, 21));
            Way continuous = new Way();
            continuous.put("highway", "residential");
            continuous.setNodes(Arrays.asList(splitWest, splitVia, splitNorth));
            DataSet junction = new DataSet(splitVia, splitWest, splitNorth, continuous);
            RestrictionDialog splitDialog = new RestrictionDialog(junction, splitVia);
            try {
                splitDialog.setModal(false);
                splitDialog.setVisible(true);
                JButton before = button(splitDialog, "from-" + continuous.getUniqueId() + "-before");
                JButton after = button(splitDialog, "to-" + continuous.getUniqueId() + "-after");
                if (before == null || after == null || junction.getWays().size() != 1)
                    throw new AssertionError("Both unsplit arms must be selectable without modifying data");
                before.doClick();
                after.doClick();
                combo(splitDialog).setSelectedIndex(6);
                JButton addSplit = command(splitDialog, I18n.tr("Add restriction"));
                boolean[] popup = {false};
                Timer timer = new Timer(250, event -> {
                    for (Window window : Window.getWindows()) {
                        if (window != splitDialog && window.isShowing()) {
                            popup[0] = true;
                            window.dispose();
                        }
                    }
                });
                timer.start();
                try {
                    addSplit.doClick();
                } finally {
                    timer.stop();
                }
                if (popup[0] || junction.getWays().size() != 2 || junction.getRelations().size() != 1)
                    throw new AssertionError("Adding must split the road and create a relation");
                if (!junction.getRelations().iterator().next().hasTag("restriction", "only_straight_on"))
                    throw new AssertionError("Split restriction must preserve the selected mandatory turn");
                if (addSplit.isEnabled() || button(splitDialog, "from-" + continuous.getUniqueId()) == null)
                    throw new AssertionError("Diagram must refresh and clear selection after split");
                UndoRedoHandler.getInstance().undo();
                if (junction.getWays().size() != 1 || continuous.getNodesCount() != 3 || !junction.getRelations().isEmpty())
                    throw new AssertionError("One undo must restore the road and remove the restriction");
                if (button(splitDialog, "from-" + continuous.getUniqueId() + "-before") == null
                        || button(splitDialog, "to-" + continuous.getUniqueId() + "-after") == null)
                    throw new AssertionError("Undo must refresh the diagram");
                UndoRedoHandler.getInstance().redo();
                if (junction.getWays().size() != 2 || junction.getRelations().size() != 1)
                    throw new AssertionError("One redo must restore split and restriction");
                if (button(splitDialog, "from-" + continuous.getUniqueId()) == null)
                    throw new AssertionError("Redo must refresh the diagram");
            } finally {
                splitDialog.dispose();
            }
        });
    }
}