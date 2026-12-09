package org.openstreetmap.josm.plugins.restrictionseditor;

import java.awt.Component;
import java.awt.Container;
import java.io.File;
import java.util.Arrays;
import javax.swing.JButton;
import javax.swing.SwingUtilities;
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

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static Relation activeRelation(DataSet data) {
        return data.getRelations().stream().filter(relation -> !relation.isDeleted()).findFirst()
                .orElseThrow(() -> new AssertionError("Missing restriction"));
    }

    public static void main(String[] args) throws Exception {
        try {
            I18n.init();
            I18n.set(args.length == 0 ? "en" : args[0]);
            I18n.addTexts(new File("dist/restrictionseditor.jar"));
            Config.setPreferencesInstance(new Preferences());
            SwingUtilities.invokeAndWait(RestrictionDialogTest::runTests);
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.exit(1);
        }
        System.exit(0);
    }

    private static void runTests() {
        Node via = new Node(new LatLon(52, 21));
        Node west = new Node(new LatLon(52, 20.999));
        Node north = new Node(new LatLon(52.001, 21));
        Node east = new Node(new LatLon(52, 21.001));
        Way first = new Way();
        first.setNodes(Arrays.asList(west, via));
        first.put("highway", "residential");
        first.put("oneway", "yes");
        Way second = new Way();
        second.setNodes(Arrays.asList(via, north));
        second.put("highway", "residential");
        Way third = new Way();
        third.setNodes(Arrays.asList(via, east));
        third.put("highway", "residential");
        DataSet data = new DataSet(via, west, north, east, first, second, third);
        RestrictionDialog dialog = new RestrictionDialog(data, via);
        try {
            dialog.setVisible(true);
            check(I18n.tr("Turn restriction editor").equals(dialog.getTitle()), "translated title");
            JButton from = button(dialog, "from-" + first.getUniqueId());
            JButton uturn = button(dialog, "add-u-turn");
            check(from != null && from.isShowing() && from.getWidth() == 44, "incoming road button");
            check(button(dialog, "ban-" + second.getUniqueId()) == null && !uturn.isVisible(), "initial state");
            from.doClick();
            check(uturn.isVisible(), "u-turn shown after selection");
            JButton ban = button(dialog, "ban-" + second.getUniqueId());
            check(ban != null && ban.isShowing() && ban.getIcon() != null, "outgoing restriction button");
            check(button(dialog, "ban-" + first.getUniqueId()) == null && !uturn.isEnabled(), "oneway u-turn unavailable");
            ban.doClick();
            Relation relation = activeRelation(data);
            check(relation.hasTag("restriction", "no_left_turn") && relation.getMember(0).getMember().equals(first)
                    && relation.getMember(1).getMember().equals(via) && relation.getMember(2).getMember().equals(second),
                    "direct turn restriction");
            check(button(dialog, "ban-" + second.getUniqueId()) != null, "selection remains after command");
                JButton straight = button(dialog, "ban-" + third.getUniqueId());
                check(straight.getToolTipText().contains(I18n.tr("No straight on")), "geometry suggests straight restriction");
                check(straight.getComponentPopupMenu() != null, "manual restriction type menu available");
                ((javax.swing.JMenuItem) straight.getComponentPopupMenu().getComponent(1)).doClick();
                straight = button(dialog, "ban-" + third.getUniqueId());
                check(straight.getToolTipText().contains(I18n.tr("No right turn")), "manual selection updates suggestion");
                check(data.getRelations().stream().filter(item -> !item.isDeleted()).count() == 1,
                        "choosing a type does not modify data");
                button(dialog, "from-" + second.getUniqueId()).doClick();
                check(!button(dialog, "ban-" + third.getUniqueId()).getToolTipText().contains(I18n.tr("No right turn")),
                    "manual selection is specific to the incoming road");
                button(dialog, "from-" + first.getUniqueId()).doClick();
                check(button(dialog, "ban-" + third.getUniqueId()).getToolTipText().contains(I18n.tr("No right turn")),
                    "manual selection is restored for the original incoming road");
                button(dialog, "ban-" + third.getUniqueId()).doClick();
                check(data.getRelations().stream().filter(item -> !item.isDeleted()).count() == 2
                    && data.getRelations().stream().anyMatch(item -> item.hasTag("restriction", "no_right_turn")
                        && item.getMember(0).getMember().equals(first)
                        && item.getMember(2).getMember().equals(third)), "multiple restrictions from one selection");
                UndoRedoHandler.getInstance().undo();
            UndoRedoHandler.getInstance().undo();
            check(data.getRelations().stream().noneMatch(item -> !item.isDeleted()), "undo restriction");
            UndoRedoHandler.getInstance().redo();
            check(activeRelation(data).hasTag("restriction", "no_left_turn"), "redo restriction");
            UndoRedoHandler.getInstance().undo();
            button(dialog, "from-" + second.getUniqueId()).doClick();
            check(uturn.isEnabled(), "two-way u-turn available");
            uturn.doClick();
            relation = activeRelation(data);
            check(relation.hasTag("restriction", "no_u_turn") && relation.getMember(0).getMember().equals(second)
                    && relation.getMember(2).getMember().equals(second), "u-turn members");
            UndoRedoHandler.getInstance().undo();
            check(data.getRelations().stream().noneMatch(item -> !item.isDeleted()), "undo u-turn");
        } finally {
            dialog.dispose();
        }

        Node merge = new Node(new LatLon(52, 21));
        Node incomingNode = new Node(new LatLon(52, 20.999));
        Node outgoingNode = new Node(new LatLon(52.0003, 20.999));
        Node continuationNode = new Node(new LatLon(52, 21.001));
        Way incoming = new Way();
        incoming.put("highway", "primary");
        incoming.put("oneway", "yes");
        incoming.setNodes(Arrays.asList(incomingNode, merge));
        Way outgoing = new Way();
        outgoing.put("highway", "primary");
        outgoing.put("oneway", "yes");
        outgoing.setNodes(Arrays.asList(merge, outgoingNode));
        Way continuation = new Way();
        continuation.put("highway", "primary");
        continuation.setNodes(Arrays.asList(merge, continuationNode));
        DataSet mergeData = new DataSet(merge, incomingNode, outgoingNode, continuationNode,
                incoming, outgoing, continuation);
        RestrictionDialog mergeDialog = new RestrictionDialog(mergeData, merge);
        try {
            mergeDialog.setVisible(true);
            button(mergeDialog, "from-" + incoming.getUniqueId()).doClick();
            JButton carriagewayBan = button(mergeDialog, "ban-" + outgoing.getUniqueId());
            check(carriagewayBan != null && carriagewayBan.getIcon() != null, "carriageway u-turn button");
            check(carriagewayBan.getToolTipText().contains(I18n.tr("No U-turn")), "u-turn tooltip");
            carriagewayBan.doClick();
            Relation relation = activeRelation(mergeData);
            check(relation.hasTag("restriction", "no_u_turn")
                    && relation.getMember(0).getMember().equals(incoming)
                    && relation.getMember(1).getMember().equals(merge)
                    && relation.getMember(2).getMember().equals(outgoing), "carriageway u-turn relation");
            UndoRedoHandler.getInstance().undo();
            check(mergeData.getRelations().stream().noneMatch(item -> !item.isDeleted()), "undo carriageway u-turn");
            UndoRedoHandler.getInstance().redo();
            check(activeRelation(mergeData).hasTag("restriction", "no_u_turn"), "redo carriageway u-turn");
            UndoRedoHandler.getInstance().undo();
        } finally {
            mergeDialog.dispose();
        }

        Node splitVia = new Node(new LatLon(52, 21));
        Node splitWest = new Node(new LatLon(52, 20.999));
        Node splitEast = new Node(new LatLon(52, 21.001));
        Way continuous = new Way();
        continuous.put("highway", "residential");
        continuous.setNodes(Arrays.asList(splitWest, splitVia, splitEast));
        DataSet junction = new DataSet(splitVia, splitWest, splitEast, continuous);
        RestrictionDialog splitDialog = new RestrictionDialog(junction, splitVia);
        try {
            splitDialog.setVisible(true);
            button(splitDialog, "from-" + continuous.getUniqueId() + "-before").doClick();
            JButton ban = button(splitDialog, "ban-" + continuous.getUniqueId() + "-after");
            check(ban != null && junction.getWays().size() == 1, "unsplit arms selectable");
            ((javax.swing.JMenuItem) ban.getComponentPopupMenu().getComponent(1)).doClick();
            ban = button(splitDialog, "ban-" + continuous.getUniqueId() + "-after");
            ban.doClick();
            Relation relation = activeRelation(junction);
            check(junction.getWays().size() == 2 && relation.hasTag("restriction", "no_right_turn")
                    && !relation.getMember(0).getMember().equals(relation.getMember(2).getMember()), "split restriction");
                check(button(splitDialog, "ban-" + relation.getMember(2).getWay().getUniqueId()) != null,
                    "incoming selection remains after split");
            UndoRedoHandler.getInstance().undo();
            check(junction.getWays().size() == 1 && continuous.getNodesCount() == 3 && junction.getRelations().isEmpty(),
                    "one undo restores split and restriction");
            check(button(splitDialog, "from-" + continuous.getUniqueId() + "-before") != null, "diagram refreshes on undo");
            UndoRedoHandler.getInstance().redo();
            check(junction.getWays().size() == 2 && activeRelation(junction).hasTag("restriction", "no_right_turn"),
                    "redo restores split and restriction");
            UndoRedoHandler.getInstance().undo();
            button(splitDialog, "from-" + continuous.getUniqueId() + "-before").doClick();
            button(splitDialog, "add-u-turn").doClick();
            relation = activeRelation(junction);
            check(junction.getWays().size() == 2 && relation.hasTag("restriction", "no_u_turn")
                    && relation.getMember(0).getMember().equals(relation.getMember(2).getMember()), "split u-turn");
            UndoRedoHandler.getInstance().undo();
            check(junction.getWays().size() == 1 && junction.getRelations().isEmpty(), "undo split u-turn");
                button(splitDialog, "from-" + continuous.getUniqueId() + "-after").doClick();
                button(splitDialog, "ban-" + continuous.getUniqueId() + "-before").doClick();
                relation = activeRelation(junction);
                check(!relation.getMember(0).getWay().equals(continuous)
                    && button(splitDialog, "ban-" + continuous.getUniqueId()) != null,
                    "incoming selection follows new split segment");
                UndoRedoHandler.getInstance().undo();
        } finally {
            splitDialog.dispose();
        }
    }
}