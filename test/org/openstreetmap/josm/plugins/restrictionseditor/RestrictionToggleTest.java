package org.openstreetmap.josm.plugins.restrictionseditor;

import java.awt.Component;
import java.awt.Container;
import java.awt.Window;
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
import org.openstreetmap.josm.spi.preferences.Config;
import org.openstreetmap.josm.tools.I18n;

public final class RestrictionToggleTest {
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    private static Component find(Container container, String name) {
        for (Component component : container.getComponents()) {
            if (name.equals(component.getName())) return component;
            if (component instanceof Container) {
                Component result = find((Container) component, name);
                if (result != null) return result;
            }
        }
        return null;
    }

    private static JOptionPane pane(Container container) {
        for (Component component : container.getComponents()) {
            if (component instanceof JOptionPane) return (JOptionPane) component;
            if (component instanceof Container) {
                JOptionPane result = pane((Container) component);
                if (result != null) return result;
            }
        }
        return null;
    }

    private static void answer(int value) {
        Timer timer = new Timer(100, event -> {
            for (Window window : Window.getWindows()) {
                if (window instanceof javax.swing.JDialog && window.isShowing()) {
                    JOptionPane option = pane((Container) window);
                    if (option != null) option.setValue(value);
                }
            }
        });
        timer.setRepeats(false);
        timer.start();
    }

    private static void selectRestriction(String value) {
        Timer timer = new Timer(100, null);
        timer.addActionListener(event -> {
            for (Window window : Window.getWindows()) {
                if (!(window instanceof javax.swing.JDialog) || !window.isShowing()) continue;
                JOptionPane option = pane((Container) window);
                if (option == null) continue;
                if (option.getSelectionValues() != null) {
                    for (Object choice : option.getSelectionValues()) {
                        if (choice.toString().contains(value)) {
                            option.setInputValue(choice);
                            option.setValue(JOptionPane.OK_OPTION);
                            timer.stop();
                            break;
                        }
                    }
                }
            }
        });
        timer.start();
    }

    private static JButton button(RestrictionDialog dialog, String name) {
        JButton result = (JButton) find(dialog, name);
        check(result != null, "missing button " + name);
        return result;
    }

    private static boolean active(JButton button) {
        return Boolean.TRUE.equals(button.getClientProperty("restriction-active"));
    }

    private static boolean hasColor(javax.swing.Icon icon) {
        java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(icon.getIconWidth(), icon.getIconHeight(),
                java.awt.image.BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D graphics = image.createGraphics();
        icon.paintIcon(null, graphics, 0, 0);
        graphics.dispose();
        for (int x = 0; x < image.getWidth(); x++) {
            for (int y = 0; y < image.getHeight(); y++) {
                int pixel = image.getRGB(x, y);
                int red = (pixel >> 16) & 255;
                int green = (pixel >> 8) & 255;
                int blue = pixel & 255;
                if ((pixel >>> 24) > 0 && (red != green || green != blue)) return true;
            }
        }
        return false;
    }

    public static void main(String[] args) throws Exception {
        try {
            I18n.init();
            Config.setPreferencesInstance(new Preferences());
            Node via = new Node(new LatLon(52, 21));
            Node west = new Node(new LatLon(52, 20.999));
            Node north = new Node(new LatLon(52.001, 21));
            Way from = new Way(123456, 1);
            from.put("highway", "residential");
            from.setNodes(Arrays.asList(west, via));
            Way to = new Way();
            to.put("highway", "residential");
            to.setNodes(Arrays.asList(via, north));
            Relation restriction = RestrictionModel.create(via, from, to, "no_left_turn");
            restriction.put("except", "bus");
            DataSet data = new DataSet(via, west, north, from, to, restriction);
            RestrictionDialog[] dialog = new RestrictionDialog[1];
            SwingUtilities.invokeAndWait(() -> {
                dialog[0] = new RestrictionDialog(data, via);
                dialog[0].setVisible(true);
                check(find(dialog[0], "existing-restrictions") == null, "no restriction list");
                JButton initialFrom = button(dialog[0], "from-" + from.getUniqueId());
                check(initialFrom.getBorder() instanceof javax.swing.border.EmptyBorder, "unselected road has no border");
                check(!button(dialog[0], "add-u-turn").isVisible(), "u-turn hidden without incoming road");
                org.openstreetmap.josm.gui.widgets.UrlLabel link =
                    (org.openstreetmap.josm.gui.widgets.UrlLabel) find(dialog[0], "incoming-road-id");
                check(!link.isVisible(), "road link hidden without selection");
                button(dialog[0], "from-" + from.getUniqueId()).doClick();
                check(link.isVisible() && link.getToolTipText().contains("https://www.openstreetmap.org/way/123456")
                    && link.getText().contains("123456"), "saved road has OSM link");
                check(!(button(dialog[0], "from-" + from.getUniqueId()).getBorder() instanceof javax.swing.border.EmptyBorder),
                    "selected road remains highlighted");
                button(dialog[0], "from-" + to.getUniqueId()).doClick();
                check(link.isVisible() && link.getToolTipText() == null && link.getText().contains(Long.toString(to.getUniqueId())),
                    "new road ID is not a link");
                button(dialog[0], "from-" + from.getUniqueId()).doClick();
                JButton ban = button(dialog[0], "ban-" + to.getUniqueId());
                ban.getParent().doLayout();
                check(active(ban) && ban.getToolTipText().contains("bus"), "existing relation and tags visible");
                check(Boolean.TRUE.equals(ban.getClientProperty("restriction-exception")) && "!".equals(ban.getText())
                    && ban.getToolTipText().contains(I18n.tr("Exception present. Right-click to edit the relation.")),
                    "exception has a visible marker and editor hint");
                check(ban.getFont().isBold() && ban.getFont().getSize2D() >= 20f,
                    "exception marker uses a large bold font");
                check(ban.getIcon().getIconWidth() + ban.getFontMetrics(ban.getFont()).stringWidth(ban.getText())
                    <= ban.getWidth() - ban.getInsets().left - ban.getInsets().right,
                    "exception marker and icon fit inside the button");
                check(ban.getWidth() == 44 && ban.getHeight() == 44 && ban.getIcon().getIconWidth() >= 24,
                    "restriction button and icon are large enough");
                check(!ban.getBounds().intersects(button(dialog[0], "from-" + to.getUniqueId()).getBounds())
                    && !ban.getBounds().intersects(button(dialog[0], "add-u-turn").getBounds()),
                    "road and u-turn buttons do not overlap");
                check(hasColor(ban.getIcon()), "active restriction icon is colored");
                check(ban.getComponentPopupMenu() != null, "relation editor remains available");
                restriction.remove("except");
                ban.doClick();
                check(restriction.isDeleted() && !from.isDeleted() && !to.isDeleted(), "delete relation only");
                check(!active(button(dialog[0], "ban-" + to.getUniqueId())), "deleted relation displayed as inactive");
                JButton inactiveBan = button(dialog[0], "ban-" + to.getUniqueId());
                check(!hasColor(inactiveBan.getIcon()), "inactive restriction icon is grayscale");
                check(!Boolean.TRUE.equals(inactiveBan.getClientProperty("restriction-exception"))
                    && "".equals(inactiveBan.getText()), "inactive restriction has no exception marker");
                UndoRedoHandler.getInstance().undo();
                check(!restriction.isDeleted() && active(button(dialog[0], "ban-" + to.getUniqueId())), "undo deletion");
                UndoRedoHandler.getInstance().redo();
                check(restriction.isDeleted() && !active(button(dialog[0], "ban-" + to.getUniqueId())), "redo deletion");
                UndoRedoHandler.getInstance().undo();
                Relation parent = new Relation();
                parent.addMember(new RelationMember("", restriction));
                data.addPrimitive(parent);
                answer(JOptionPane.OK_OPTION);
                button(dialog[0], "ban-" + to.getUniqueId()).doClick();
                check(!restriction.isDeleted(), "referenced relation protected");
                data.removePrimitive(parent);
                restriction.put("except", "bus");
                JButton uturn = button(dialog[0], "add-u-turn");
                check(!active(uturn), "u-turn initially inactive");
                check(!hasColor(uturn.getIcon()), "inactive u-turn is grayscale");
                uturn.doClick();
                check(active(button(dialog[0], "add-u-turn")), "new u-turn shown active");
                check(hasColor(button(dialog[0], "add-u-turn").getIcon()), "active u-turn is colored");
                button(dialog[0], "add-u-turn").doClick();
                check(!active(button(dialog[0], "add-u-turn")), "u-turn can be switched off");
                restriction.put("restriction", "only_right_turn");
            });
            SwingUtilities.invokeAndWait(() -> {
                JButton ban = button(dialog[0], "ban-" + to.getUniqueId());
                check(active(ban) && ban.getToolTipText().contains("only_right_turn"), "external tag changes update button");
                restriction.remove("except");
            });
            SwingUtilities.invokeAndWait(() -> {
                JButton ban = button(dialog[0], "ban-" + to.getUniqueId());
                check(!Boolean.TRUE.equals(ban.getClientProperty("restriction-exception")) && "".equals(ban.getText()),
                        "removing the exception updates the marker");
                restriction.put("except", "bus");
            });
            SwingUtilities.invokeAndWait(() -> {
                JButton ban = button(dialog[0], "ban-" + to.getUniqueId());
                check(Boolean.TRUE.equals(ban.getClientProperty("restriction-exception")) && "!".equals(ban.getText()),
                        "adding the exception updates the marker");
                restriction.addMember(new RelationMember("to", from));
            });
            SwingUtilities.invokeAndWait(() -> {
                JButton ban = button(dialog[0], "ban-" + to.getUniqueId());
                check(active(ban) && "?!".equals(ban.getText()) && ban.getComponentPopupMenu() != null,
                        "ambiguous restriction directs to editor");
                restriction.removeMember(restriction.getMembersCount() - 1);
                restriction.remove("restriction");
                restriction.put("restriction:conditional", "no_left_turn @ (Mo-Fr)");
            });
            SwingUtilities.invokeAndWait(() -> {
                JButton ban = button(dialog[0], "ban-" + to.getUniqueId());
                check(active(ban) && "?!".equals(ban.getText()) && ban.getToolTipText().contains("Mo-Fr"),
                        "conditional restriction is visible");
                Relation second = RestrictionModel.create(via, from, to, "no_right_turn");
                data.addPrimitive(second);
                });
                SwingUtilities.invokeAndWait(() -> {
                JButton ban = button(dialog[0], "ban-" + to.getUniqueId());
                check(ban.getComponentPopupMenu().getComponentCount() == 2, "both relations can be edited");
                check(Boolean.TRUE.equals(ban.getClientProperty("restriction-exception")),
                    "exception remains visible among multiple relations");
                selectRestriction("no_right_turn");
                ban.doClick();
                check(!restriction.isDeleted() && data.getRelations().stream()
                    .anyMatch(item -> item.hasTag("restriction", "no_right_turn") && item.isDeleted()),
                    "only selected restriction removed");
                UndoRedoHandler.getInstance().undo();
                check(button(dialog[0], "ban-" + to.getUniqueId()).getComponentPopupMenu().getComponentCount() == 2,
                    "undo restores both relations");
                Relation exceptionUturn = RestrictionModel.create(via, from, from, "no_u_turn");
                exceptionUturn.put("except", "bus");
                data.addPrimitive(exceptionUturn);
            });
            SwingUtilities.invokeAndWait(() -> {
                JButton uturn = button(dialog[0], "add-u-turn");
                check(Boolean.TRUE.equals(uturn.getClientProperty("restriction-exception"))
                        && "!".equals(uturn.getText()) && uturn.getToolTipText().contains("bus"),
                        "u-turn exception has a marker and details");
                from.put("oneway", "-1");
            });
            SwingUtilities.invokeAndWait(() -> {
                check(!button(dialog[0], "add-u-turn").isVisible(), "u-turn hidden after incoming direction becomes invalid");
                check(!find(dialog[0], "incoming-road-id").isVisible(), "road link hidden after selection is cleared");
                dialog[0].dispose();
            });
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.exit(1);
        }
        System.exit(0);
    }
}