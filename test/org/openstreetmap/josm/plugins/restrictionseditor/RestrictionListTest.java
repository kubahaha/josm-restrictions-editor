package org.openstreetmap.josm.plugins.restrictionseditor;

import java.awt.Component;
import java.awt.Container;
import java.awt.Window;
import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import javax.swing.JButton;
import javax.swing.JList;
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
                JList<?> list = (JList<?>) find(dialog, "existing-restrictions");
                JButton edit = (JButton) find(dialog, "edit-restriction");
                JButton delete = (JButton) find(dialog, "delete-restriction");
                check(list.getModel().getSize() == 1 && !edit.isEnabled() && !delete.isEnabled(), "initial list");
                list.setSelectedIndex(0);
                check(edit.isEnabled() && delete.isEnabled(), "selected actions enabled");
                edit.doClick();
                RelationDialogManager manager = RelationDialogManager.getRelationDialogManager();
                check(manager.isOpenInEditor(layer, restriction), "opens JOSM relation editor");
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
                check(list.getModel().getSize() == 1 && list.getSelectedValue() == restriction, "edited relation remains selected");
                check(restriction.hasTag("except", "bus"), "editing preserves other tags");
                answerDialog(JOptionPane.NO_OPTION);
                delete.doClick();
                check(!restriction.isDeleted() && list.getModel().getSize() == 1, "cancel deletion");
                answerDialog(JOptionPane.YES_OPTION);
                delete.doClick();
                check(restriction.isDeleted() && list.getModel().getSize() == 0, "delete relation");
                check(!from.isDeleted() && !to.isDeleted(), "delete preserves roads");
                UndoRedoHandler.getInstance().undo();
                check(!restriction.isDeleted() && list.getModel().getSize() == 1, "undo deletion");
                UndoRedoHandler.getInstance().redo();
                check(restriction.isDeleted() && list.getModel().getSize() == 0, "redo deletion");
                UndoRedoHandler.getInstance().undo();
                Relation parent = new Relation();
                parent.addMember(new RelationMember("", restriction));
                data.addPrimitive(parent);
                list.setSelectedIndex(0);
                answerDialog(JOptionPane.OK_OPTION);
                delete.doClick();
                check(!restriction.isDeleted() && parent.getMembersCount() == 1, "referenced relation is protected");
            } finally {
                dialog.dispose();
            }
        });
        RestrictionDialog[] externalDialog = new RestrictionDialog[1];
        Relation extra = RestrictionModel.create(via, from, to, "only_straight_on");
        Relation other = new Relation();
        other.put("type", "restriction");
        other.addMember(new RelationMember("from", via));
        SwingUtilities.invokeAndWait(() -> {
            externalDialog[0] = new RestrictionDialog(data, via);
            externalDialog[0].setVisible(true);
            data.addPrimitive(extra);
            data.addPrimitive(other);
        });
        SwingUtilities.invokeAndWait(() -> {
            JList<?> list = (JList<?>) find(externalDialog[0], "existing-restrictions");
            check(list.getModel().getSize() == 2, "external addition and via role filtering");
            extra.put("type", "route");
        });
        SwingUtilities.invokeAndWait(() -> {
            JList<?> list = (JList<?>) find(externalDialog[0], "existing-restrictions");
            check(list.getModel().getSize() == 1, "external tag changes refresh list");
            MainApplication.getLayerManager().removeLayer(layer);
        });
        SwingUtilities.invokeAndWait(() -> {
            check(!externalDialog[0].isDisplayable(), "closed layer closes restriction editor");
        });
    }
}