package org.openstreetmap.josm.plugins.restrictionseditor;

import java.awt.Component;
import java.awt.Container;
import java.awt.Window;
import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import javax.swing.JButton;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import org.openstreetmap.josm.data.Preferences;
import org.openstreetmap.josm.data.UndoRedoHandler;
import org.openstreetmap.josm.data.coor.LatLon;
import org.openstreetmap.josm.data.osm.DataSet;
import org.openstreetmap.josm.data.osm.Node;
import org.openstreetmap.josm.data.osm.Relation;
import org.openstreetmap.josm.data.osm.RelationMember;
import org.openstreetmap.josm.data.osm.Way;
import org.openstreetmap.josm.gui.MainApplication;
import org.openstreetmap.josm.gui.MainMenu;
import org.openstreetmap.josm.gui.dialogs.relation.RelationDialogManager;
import org.openstreetmap.josm.gui.dialogs.relation.RelationEditor;
import org.openstreetmap.josm.gui.dialogs.relation.GenericRelationEditor;
import org.openstreetmap.josm.gui.layer.OsmDataLayer;
import org.openstreetmap.josm.gui.tagging.TagEditorPanel;
import org.openstreetmap.josm.spi.preferences.Config;
import org.openstreetmap.josm.spi.preferences.IBaseDirectories;

public final class RestrictionListTest {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static Component find(Container container, String name) {
        for (Component component : container.getComponents()) {
            if (name.equals(component.getName())) return component;
            if (component instanceof Container) {
                Component found = find((Container) component, name);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void answerDialog(int answer) {
        Timer timer = new Timer(100, event -> {
            for (Window window : Window.getWindows()) {
                if (window instanceof javax.swing.JDialog && window.isShowing()) {
                    JOptionPane pane = findOptionPane((Container) window);
                    if (pane != null) pane.setValue(answer);
                }
            }
        });
        timer.setRepeats(false);
        timer.start();
    }

    private static JOptionPane findOptionPane(Container container) {
        for (Component component : container.getComponents()) {
            if (component instanceof JOptionPane) return (JOptionPane) component;
            if (component instanceof Container) {
                JOptionPane found = findOptionPane((Container) component);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void selectRestriction(String value) {
        Timer timer = new Timer(100, null);
        timer.addActionListener(event -> {
            for (Window window : Window.getWindows()) {
                if (!(window instanceof javax.swing.JDialog) || !window.isShowing()) continue;
                JOptionPane pane = findOptionPane((Container) window);
                if (pane == null || pane.getSelectionValues() == null) continue;
                for (Object choice : pane.getSelectionValues()) {
                    if (choice.toString().contains(value)) {
                        pane.setInputValue(choice);
                        pane.setValue(JOptionPane.OK_OPTION);
                        timer.stop();
                        return;
                    }
                }
            }
        });
        timer.start();
    }

    private static TagEditorPanel findTagEditor(Container container) {
        for (Component component : container.getComponents()) {
            if (component instanceof TagEditorPanel) return (TagEditorPanel) component;
            if (component instanceof Container) {
                TagEditorPanel found = findTagEditor((Container) component);
                if (found != null) return found;
            }
        }
        return null;
    }

    public static void main(String[] args) throws Exception {
        try {
            runTests();
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.exit(1);
        }
        System.exit(0);
    }

    private static void runTests() throws Exception {
        File directory = Files.createTempDirectory("restriction-list-test-").toFile();
        Config.setBaseDirectoriesProvider(new IBaseDirectories() {
            @Override public File getPreferencesDirectory(boolean create) { return directory; }
            @Override public File getUserDataDirectory(boolean create) { return directory; }
            @Override public File getCacheDirectory(boolean create) { return directory; }
        });
        Preferences preferences = new Preferences();
        preferences.enableSaveOnPut(false);
        Config.setPreferencesInstance(preferences);
        java.lang.reflect.Field contentField = MainApplication.class.getDeclaredField("contentPanePrivate");
        contentField.setAccessible(true);
        contentField.set(null, new javax.swing.JPanel());
        java.lang.reflect.Field toolbarField = MainApplication.class.getDeclaredField("toolbar");
        toolbarField.setAccessible(true);
        toolbarField.set(null, new org.openstreetmap.josm.gui.preferences.ToolbarPreferences());
        java.lang.reflect.Field menuField = MainApplication.class.getDeclaredField("menu");
        menuField.setAccessible(true);
        menuField.set(null, new MainMenu());
        Node via = new Node(new LatLon(52, 21));
        Node west = new Node(new LatLon(52, 20.999));
        Node north = new Node(new LatLon(52.001, 21));
        Way from = new Way();
        from.setNodes(Arrays.asList(west, via));
        from.put("highway", "residential");
        Way to = new Way();
        to.setNodes(Arrays.asList(via, north));
        to.put("highway", "residential");
        Relation restriction = RestrictionModel.create(via, from, to, "no_left_turn");
        restriction.put("except", "bus");
        DataSet data = new DataSet(via, west, north, from, to, restriction);
        OsmDataLayer layer = new OsmDataLayer(data, "test", null);
        SwingUtilities.invokeAndWait(() -> {
            org.openstreetmap.josm.gui.dialogs.LayerListDialog.createInstance(MainApplication.getLayerManager());
            MainApplication.getLayerManager().addLayer(layer);
            RestrictionDialog dialog = new RestrictionDialog(data, via);
            try {
                dialog.setVisible(true);
                check(find(dialog, "existing-restrictions") == null, "restriction list removed");
                ((JButton) find(dialog, "from-" + from.getUniqueId())).doClick();
                JButton ban = (JButton) find(dialog, "ban-" + to.getUniqueId());
                check(Boolean.TRUE.equals(ban.getClientProperty("restriction-active")), "existing relation shown");
                ban.doClick();
                RelationDialogManager manager = RelationDialogManager.getRelationDialogManager();
                check(!restriction.isDeleted() && manager.isOpenInEditor(layer, restriction),
                    "clicking an exception opens JOSM relation editor without deleting it");
                RelationEditor editor = manager.getEditorForRelation(layer, restriction);
                check(editor.isShowing(), "relation editor is accessible");
                TagEditorPanel tags = findTagEditor(editor);
                check(tags != null, "relation editor contains tag editor");
                org.openstreetmap.josm.gui.tagging.TagModel tag = tags.getModel().get("restriction");
                check(tag != null, "restriction tag found");
                tags.getModel().updateTagValue(tag, "only_right_turn");
                ((GenericRelationEditor) editor).apply();
                check(restriction.hasTag("restriction", "only_right_turn"), "relation editor applies change");
                editor.dispose();
                UndoRedoHandler.getInstance().undo();
                check(restriction.hasTag("restriction", "no_left_turn"), "undo relation edit");
                UndoRedoHandler.getInstance().redo();
                check(restriction.hasTag("restriction", "only_right_turn"), "redo relation edit");
                ban = (JButton) find(dialog, "ban-" + to.getUniqueId());
                check(Boolean.TRUE.equals(ban.getClientProperty("restriction-active")), "edited relation remains visible");
                check(restriction.hasTag("except", "bus"), "editing preserves other tags");
                restriction.remove("except");
                ban.doClick();
                check(restriction.isDeleted(), "delete relation");
                check(!from.isDeleted() && !to.isDeleted(), "delete preserves roads");
                UndoRedoHandler.getInstance().undo();
                check(!restriction.isDeleted() && Boolean.TRUE.equals(((JButton) find(dialog, "ban-" + to.getUniqueId()))
                    .getClientProperty("restriction-active")), "undo deletion");
                UndoRedoHandler.getInstance().redo();
                check(restriction.isDeleted() && Boolean.FALSE.equals(((JButton) find(dialog, "ban-" + to.getUniqueId()))
                    .getClientProperty("restriction-active")), "redo deletion");
                UndoRedoHandler.getInstance().undo();
                Relation parent = new Relation();
                parent.addMember(new RelationMember("", restriction));
                data.addPrimitive(parent);
                answerDialog(JOptionPane.OK_OPTION);
                ((JButton) find(dialog, "ban-" + to.getUniqueId())).doClick();
                check(!restriction.isDeleted() && parent.getMembersCount() == 1, "referenced relation is protected");
                restriction.put("except", "bus");
            } finally {
                dialog.dispose();
            }
        });
        RestrictionDialog[] externalDialog = new RestrictionDialog[1];
        Relation extra = RestrictionModel.create(via, from, to, "only_straight_on");
        Relation exceptionUturn = RestrictionModel.create(via, from, from, "no_u_turn");
        exceptionUturn.put("except", "bus");
        Relation other = new Relation();
        other.put("type", "restriction");
        other.addMember(new RelationMember("from", via));
        SwingUtilities.invokeAndWait(() -> {
            externalDialog[0] = new RestrictionDialog(data, via);
            externalDialog[0].setVisible(true);
            ((JButton) find(externalDialog[0], "from-" + from.getUniqueId())).doClick();
            data.addPrimitive(extra);
            data.addPrimitive(exceptionUturn);
            data.addPrimitive(other);
        });
        SwingUtilities.invokeAndWait(() -> {
            JButton ban = (JButton) find(externalDialog[0], "ban-" + to.getUniqueId());
            check(ban.getComponentPopupMenu().getComponentCount() == 2, "external addition and via role filtering");
                RelationDialogManager manager = RelationDialogManager.getRelationDialogManager();
                selectRestriction("except=bus");
                ban.doClick();
                check(!restriction.isDeleted() && manager.isOpenInEditor(layer, restriction),
                    "selecting an exception among several relations opens the editor");
                manager.getEditorForRelation(layer, restriction).dispose();
                selectRestriction("only_straight_on");
                ban.doClick();
                check(extra.isDeleted() && !restriction.isDeleted(), "selecting a plain relation still deletes it");
                UndoRedoHandler.getInstance().undo();
                check(!extra.isDeleted(), "deletion of plain relation can be undone");
                ((JButton) find(externalDialog[0], "add-u-turn")).doClick();
                check(!exceptionUturn.isDeleted() && manager.isOpenInEditor(layer, exceptionUturn),
                    "u-turn exception opens the editor without deletion");
                manager.getEditorForRelation(layer, exceptionUturn).dispose();
            extra.put("type", "route");
        });
        SwingUtilities.invokeAndWait(() -> {
            JButton ban = (JButton) find(externalDialog[0], "ban-" + to.getUniqueId());
            check(ban.getComponentPopupMenu().getComponentCount() == 1, "external tag changes refresh diagram");
            MainApplication.getLayerManager().removeLayer(layer);
        });
        SwingUtilities.invokeAndWait(() -> {
            check(!externalDialog[0].isDisplayable(), "closed layer closes restriction editor");
        });
    }
}