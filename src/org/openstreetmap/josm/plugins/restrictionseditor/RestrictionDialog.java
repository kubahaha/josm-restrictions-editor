package org.openstreetmap.josm.plugins.restrictionseditor;

import static org.openstreetmap.josm.tools.I18n.tr;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.Icon;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.SwingUtilities;
import org.openstreetmap.josm.command.DeleteCommand;
import org.openstreetmap.josm.command.SequenceCommand;
import org.openstreetmap.josm.data.UndoRedoHandler;
import org.openstreetmap.josm.data.osm.DataSet;
import org.openstreetmap.josm.data.osm.Node;
import org.openstreetmap.josm.data.osm.Relation;
import org.openstreetmap.josm.data.osm.RelationMember;
import org.openstreetmap.josm.data.osm.Way;
import org.openstreetmap.josm.data.osm.event.DataSetListenerAdapter;
import org.openstreetmap.josm.gui.MainApplication;
import org.openstreetmap.josm.gui.dialogs.relation.RelationEditor;
import org.openstreetmap.josm.gui.layer.LayerManager;
import org.openstreetmap.josm.gui.layer.OsmDataLayer;
import org.openstreetmap.josm.gui.widgets.UrlLabel;
import org.openstreetmap.josm.tools.ImageProvider;

final class RestrictionDialog extends JDialog {
    private final DataSet data;
    private final Node via;
    private final List<Way> roads;
    private RestrictionModel.Arm from;
    private final Map<RestrictionModel.Arm, Map<RestrictionModel.Arm, String>> turnTypes = new HashMap<>();
    private final JLabel fromLabel = new JLabel(tr("Not selected"));
    private final UrlLabel fromLink = new UrlLabel();
    private final Kind[] kinds = {
        new Kind(tr("No left turn"), "no_left_turn"),
        new Kind(tr("No right turn"), "no_right_turn"),
        new Kind(tr("No straight on"), "no_straight_on"),
        new Kind(tr("No U-turn"), "no_u_turn"),
        new Kind(tr("Only left turn"), "only_left_turn"),
        new Kind(tr("Only right turn"), "only_right_turn"),
        new Kind(tr("Only straight on"), "only_straight_on")
    };
    private final Diagram diagram;
    private boolean disposed;
    private final DataSetListenerAdapter dataListener = new DataSetListenerAdapter(event ->
            SwingUtilities.invokeLater(() -> {
                if (!disposed) refreshDiagram();
            }));
    private final LayerManager.LayerChangeListener layerListener = new LayerManager.LayerChangeListener() {
        @Override public void layerAdded(LayerManager.LayerAddEvent event) { }
        @Override public void layerOrderChanged(LayerManager.LayerOrderChangeEvent event) { }
        @Override public void layerRemoving(LayerManager.LayerRemoveEvent event) {
            if (event.getRemovedLayer() instanceof OsmDataLayer
                    && ((OsmDataLayer) event.getRemovedLayer()).getDataSet() == data) {
                SwingUtilities.invokeLater(() -> { if (!disposed) dispose(); });
            }
        }
    };
    private final UndoRedoHandler.CommandQueueListener historyListener = (undo, redo) -> {
        if (SwingUtilities.isEventDispatchThread()) refreshDiagram();
        else SwingUtilities.invokeLater(this::refreshDiagram);
    };

    RestrictionDialog(DataSet data, Node via) {
        super(MainApplication.getMainFrame(), tr("Turn restriction editor"), false);
        this.data = data;
        this.via = via;
        this.roads = RestrictionModel.roads(via);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        diagram = new Diagram();
        UndoRedoHandler.getInstance().addCommandQueueListener(historyListener);
        data.addDataSetListener(dataListener);
        MainApplication.getLayerManager().addLayerChangeListener(layerListener);
        diagram.setPreferredSize(new Dimension(640, 420));
        diagram.setBackground(new Color(245, 247, 244));
        JPanel fields = new JPanel();
        fields.add(new JLabel(tr("Incoming road")));
        fields.add(fromLabel);
        fromLink.setName("incoming-road-id");
        fromLink.setVisible(false);
        fields.add(fromLink);
        JPanel buttons = new JPanel();
        JButton close = new JButton(tr("Close"));
        close.addActionListener(event -> dispose());
        buttons.add(close);
        JPanel bottom = new JPanel(new BorderLayout(0, 10));
        bottom.setBorder(BorderFactory.createEmptyBorder(10, 12, 8, 12));
        bottom.add(fields, BorderLayout.CENTER);
        bottom.add(buttons, BorderLayout.SOUTH);
        add(diagram, BorderLayout.CENTER);
        add(bottom, BorderLayout.SOUTH);
        pack();
        setLocationRelativeTo(MainApplication.getMainFrame());
    }

    private void addRestriction(RestrictionModel.Arm to, String type) {
        if (from == null || to == null || type == null) return;
        try {
            SequenceCommand command = RestrictionModel.prepare(data, via, from, to, type);
            Relation relation = (Relation) command.getLastCommand().getParticipatingPrimitives().iterator().next();
            UndoRedoHandler.getInstance().add(command);
            if (relation.getDataSet() == data && relation.isUsable()) {
                Way fromWay = relation.getMember(0).getWay();
                selectRoad(new RestrictionModel.Arm(fromWay, via.equals(fromWay.firstNode()) ? 1 : -1));
            }
        } catch (IllegalArgumentException exception) {
            JOptionPane.showMessageDialog(this, exception.getMessage());
        }
    }

    private void refreshDiagram() {
        roads.clear();
        if (via.getDataSet() == data && via.isUsable()) roads.addAll(RestrictionModel.roads(via));
        if (from != null && (!roads.contains(from.way) || !RestrictionModel.canTravel(from, via, true))) from = null;
        updateFromLabel();
        diagram.refresh();
    }

    private String restrictionName(Relation relation) {
        String type = relation.get("restriction");
        if (type == null) {
            type = relation.getKeys().entrySet().stream()
                    .filter(entry -> entry.getKey().startsWith("restriction:"))
                    .map(entry -> entry.getKey() + "=" + entry.getValue()).findFirst().orElse("restriction");
        }
        String label = type;
        for (Kind candidate : kinds) {
            if (candidate.value.equals(type)) label = candidate.label;
        }
        String fromName = "?", toName = "?";
        for (RelationMember member : relation.getMembers()) {
            if (!member.isWay()) continue;
            if ("from".equals(member.getRole())) fromName = restrictionRoadName(member.getWay());
            if ("to".equals(member.getRole())) toName = restrictionRoadName(member.getWay());
        }
        return label + " (" + relation.getUniqueId() + "): " + fromName + " -> " + toName
            + " " + relation.getKeys();
    }

    private String restrictionRoadName(Way way) {
        String name = way.get("name");
        if (name == null) name = way.get("highway");
        return (name == null ? tr("Road") : name) + " (" + way.getUniqueId() + ")";
    }

    private void editRestriction(Relation relation) {
        if (relation == null || relation.getDataSet() != data || !relation.isUsable() || data.isLocked()) return;
        for (OsmDataLayer layer : MainApplication.getLayerManager().getLayersOfType(OsmDataLayer.class)) {
            if (layer.getDataSet() == data) {
                RelationEditor.getEditor(layer, relation, Collections.emptyList()).setVisible(true);
                return;
            }
        }
        JOptionPane.showMessageDialog(this, tr("The data layer is no longer available."));
    }

    private void deleteRestriction(Relation relation, RestrictionModel.Arm incoming, RestrictionModel.Arm outgoing) {
        if (relation == null || relation.getDataSet() != data || !relation.isUsable() || data.isLocked()) return;
        if (!RestrictionModel.restrictions(via, incoming, outgoing).contains(relation)) return;
        if (hasException(relation)) {
            editRestriction(relation);
            return;
        }
        if (relation.getReferrers().stream().anyMatch(primitive -> !primitive.isDeleted())) {
            JOptionPane.showMessageDialog(this, tr("Cannot delete the restriction because it is a member of another relation."));
            return;
        }
        UndoRedoHandler.getInstance().add(new DeleteCommand(data, relation));
    }

    private void toggleRestriction(RestrictionModel.Arm to, String type) {
        if (from == null || to == null || data.isLocked()) return;
        RestrictionModel.Arm incoming = from;
        List<Relation> matches = RestrictionModel.restrictions(via, incoming, to);
        List<Relation> related = RestrictionModel.relatedRestrictions(via, incoming, to);
        if (related.size() != matches.size()) {
            Relation relation = chooseRestriction(related, tr("Edit"));
            if (relation != null) editRestriction(relation);
            return;
        }
        if (matches.isEmpty()) {
            if (type != null) addRestriction(to, type);
            else {
                Kind selected = (Kind) JOptionPane.showInputDialog(this, tr("Restriction type"), tr("Add restriction"),
                        JOptionPane.QUESTION_MESSAGE, null, new Kind[] {kinds[0], kinds[1], kinds[2]}, kinds[0]);
                if (selected != null) addRestriction(to, selected.value);
            }
        } else if (matches.size() == 1) {
            deleteRestriction(matches.get(0), incoming, to);
        } else {
            Relation relation = chooseRestriction(matches, matches.stream().anyMatch(this::hasException)
                    ? tr("Existing restrictions") : tr("Delete restriction"));
            if (relation != null) deleteRestriction(relation, incoming, to);
        }
    }

    private boolean hasException(Relation relation) {
        String exceptions = relation.get("except");
        return exceptions != null && !exceptions.trim().isEmpty();
    }

    private Relation chooseRestriction(List<Relation> relations, String action) {
        if (relations.size() == 1) return relations.get(0);
        String[] options = relations.stream().map(this::restrictionName).toArray(String[]::new);
        String selected = (String) JOptionPane.showInputDialog(this, action, tr("Existing restrictions"),
                JOptionPane.QUESTION_MESSAGE, null, options, options[0]);
        if (selected == null) return null;
        for (int index = 0; index < options.length; index++) {
            if (options[index].equals(selected)) return relations.get(index);
        }
        return null;
    }

    private void configureRestrictionButton(JButton button, RestrictionModel.Arm target, String type, String destination) {
        List<Relation> matches = RestrictionModel.restrictions(via, from, target);
        List<Relation> related = RestrictionModel.relatedRestrictions(via, from, target);
        boolean ambiguous = related.size() != matches.size();
        boolean active = !related.isEmpty();
        boolean hasException = related.stream().anyMatch(this::hasException);
        button.putClientProperty("restriction-active", active);
        button.putClientProperty("restriction-exception", hasException);
        String displayType = active ? related.get(0).get("restriction") : type;
        String description = (ambiguous || (related.size() == 1 && hasException) ? tr("Edit")
            : active && hasException ? tr("Existing restrictions")
            : active ? tr("Delete restriction") : tr("Add restriction")) + ": " + destination;
        button.setIcon(null);
        button.setText("");
        for (Kind candidate : kinds) {
            if (ambiguous) break;
            if (candidate.value.equals(displayType)) {
                button.setIcon(active ? candidate.icon : candidate.grayscaleIcon);
                description += " - " + candidate.label;
                break;
            }
        }
        if (button.getIcon() == null) button.setText("?");
        button.setFont(button.getFont().deriveFont(java.awt.Font.BOLD, 20f));
        if (hasException) {
            button.setText(button.getText() + "i");
            button.setIconTextGap(0);
            description += " - " + tr("Exception present. Right-click to edit the relation.");
        }
        button.setForeground(active ? new Color(169, 40, 30) : Color.DARK_GRAY);
        if (active) {
            for (Relation relation : related) description += " | " + restrictionName(relation);
            JPopupMenu menu = new JPopupMenu();
            for (Relation relation : related) {
                JMenuItem item = new JMenuItem(tr("Edit") + ": " + restrictionName(relation));
                item.addActionListener(event -> editRestriction(relation));
                menu.add(item);
            }
            button.setComponentPopupMenu(menu);
        } else if (from != null && target != null && !from.equals(target)) {
            RestrictionModel.Arm incoming = from;
            JPopupMenu menu = new JPopupMenu();
            ButtonGroup group = new ButtonGroup();
            for (int index = 0; index < 4; index++) {
                Kind candidate = kinds[index];
                JRadioButtonMenuItem item = new JRadioButtonMenuItem(candidate.label, candidate.icon,
                        candidate.value.equals(type));
                item.setName("choose-" + candidate.value);
                item.addActionListener(event -> {
                    turnTypes.computeIfAbsent(incoming, key -> new HashMap<>()).put(target, candidate.value);
                    diagram.refresh();
                });
                group.add(item);
                menu.add(item);
            }
            button.setComponentPopupMenu(menu);
        } else {
            button.setComponentPopupMenu(null);
        }
        button.setBackground(Color.WHITE);
        button.setBorder(BorderFactory.createLineBorder(new Color(105, 117, 112), 1));
        button.setOpaque(true);
        button.setContentAreaFilled(true);
        button.setToolTipText(description);
        button.getAccessibleContext().setAccessibleName(description);
    }

    @Override public void dispose() {
        disposed = true;
        data.removeDataSetListener(dataListener);
        MainApplication.getLayerManager().removeLayerChangeListener(layerListener);
        UndoRedoHandler.getInstance().removeCommandQueueListener(historyListener);
        super.dispose();
    }

    private String roadName(Way way) {
        String name = way.get("name");
        return (roads.indexOf(way) + 1) + ". " + (name == null ? way.get("highway") : name)
                + " (" + way.getUniqueId() + ")";
    }

    private void selectRoad(RestrictionModel.Arm arm) {
        from = arm;
        updateFromLabel();
        diagram.refresh();
    }

    private void updateFromLabel() {
        if (from == null) {
            fromLabel.setText(tr("Not selected"));
            fromLink.setUrl("");
            fromLink.setVisible(false);
            return;
        }
        Way way = from.way;
        String name = way.get("name");
        if (name == null) name = way.get("highway");
        fromLabel.setText((roads.indexOf(way) + 1) + ". " + (name == null ? tr("Road") : name));
        long id = way.getUniqueId();
        fromLink.setUrl(id > 0 ? "https://www.openstreetmap.org/way/" + id : "");
        fromLink.setDescription("(" + id + ")");
        fromLink.setVisible(true);
    }

    private static final class Kind {
        final String label, value;
        final Icon icon;
        final Icon grayscaleIcon;
        Kind(String label, String value) {
            this.label = label;
            this.value = value;
            String iconName = value.startsWith("no_") && !"no_u_turn".equals(value) ? value + "_red" : value;
            this.icon = new ImageProvider("presets/vehicle/restriction/turn_restrictions/" + iconName)
                    .setMaxSize(new Dimension(32, 32)).get();
            BufferedImage image = new BufferedImage(icon.getIconWidth(), icon.getIconHeight(), BufferedImage.TYPE_INT_ARGB);
            Graphics2D graphics = image.createGraphics();
            icon.paintIcon(null, graphics, 0, 0);
            graphics.dispose();
            for (int x = 0; x < image.getWidth(); x++) {
                for (int y = 0; y < image.getHeight(); y++) {
                    int pixel = image.getRGB(x, y);
                    int gray = (int) (0.299 * ((pixel >> 16) & 255) + 0.587 * ((pixel >> 8) & 255)
                            + 0.114 * (pixel & 255));
                    image.setRGB(x, y, (pixel & 0xff000000) | (gray << 16) | (gray << 8) | gray);
                }
            }
            this.grayscaleIcon = new ImageIcon(image);
        }
        @Override public String toString() { return label; }
    }

    private final class Diagram extends JPanel {
        private final List<RoadButton> roadButtons = new ArrayList<>();
        private final JButton uturn = new JButton();

        Diagram() {
            setLayout(null);
            uturn.setName("add-u-turn");
            uturn.setMargin(new java.awt.Insets(0, 0, 0, 0));
            uturn.addActionListener(event -> toggleRestriction(from, "no_u_turn"));
            refresh();
        }

        void refresh() {
            removeAll();
            roadButtons.clear();
            for (Way way : roads) {
                for (int side : new int[] {-1, 1}) {
                    RestrictionModel.Arm arm = new RestrictionModel.Arm(way, side);
                    if (direction(arm) == null) continue;
                    if (RestrictionModel.canTravel(arm, via, true)) {
                        RoadButton button = new RoadButton(arm, true, null);
                        roadButtons.add(button);
                        add(button);
                    }
                    if (from != null && !from.equals(arm) && RestrictionModel.canTravel(arm, via, false)) {
                        String type = turnTypes.getOrDefault(from, Collections.emptyMap())
                            .getOrDefault(arm, RestrictionModel.turnType(via, from, arm));
                        RoadButton button = new RoadButton(arm, false, type);
                        roadButtons.add(button);
                        add(button);
                    }
                }
            }
            uturn.setEnabled(from != null && RestrictionModel.canTravel(from, via, false) && !data.isLocked());
            uturn.setVisible(from != null);
            configureRestrictionButton(uturn, from, "no_u_turn", tr("No U-turn"));
            add(uturn);
            revalidate();
            repaint();
        }

        private Point2D.Double direction(RestrictionModel.Arm arm) {
            if (!via.isLatLonKnown()) return null;
            int position = arm.way.getNodes().indexOf(via) + arm.side;
            if (position < 0 || position >= arm.way.getNodesCount()) return null;
            Node adjacent = arm.way.getNode(position);
            if (!adjacent.isLatLonKnown()) return null;
            double east = (adjacent.lon() - via.lon()) * Math.cos(Math.toRadians(via.lat()));
            double south = via.lat() - adjacent.lat();
            double length = Math.hypot(east, south);
            return length == 0 ? null : new Point2D.Double(east / length, south / length);
        }

        @Override public void doLayout() {
            int radius = Math.max(30, Math.min(getWidth(), getHeight()) / 2 - 45);
            for (RoadButton button : roadButtons) {
                Point2D.Double direction = direction(button.arm);
                if (direction == null) {
                    button.setVisible(false);
                    continue;
                }
                button.setVisible(true);
                double distance = button.incoming ? 0.96 : 0.50;
                int centerX = (int) (getWidth() / 2.0 + direction.x * radius * distance);
                int centerY = (int) (getHeight() / 2.0 + direction.y * radius * distance);
                button.setBounds(centerX - 22, centerY - 22, 44, 44);
            }
            uturn.setBounds(getWidth() / 2 - 10, getHeight() / 2 - 10, 44, 44);
        }

        private final class RoadButton extends JButton {
            private final RestrictionModel.Arm arm;
            private final boolean incoming;

            RoadButton(RestrictionModel.Arm arm, boolean incoming, String type) {
                this.arm = arm;
                this.incoming = incoming;
                String action = incoming ? tr("Incoming: {0}", roadName(arm.way))
                    : tr("Add restriction") + ": " + tr("Outgoing: {0}", roadName(arm.way));
                String suffix = RestrictionModel.endpoint(arm.way, via) ? "" : (arm.side < 0 ? "-before" : "-after");
                setName((incoming ? "from-" : "ban-") + arm.way.getUniqueId() + suffix);
                setToolTipText(action);
                getAccessibleContext().setAccessibleName(action);
                if (incoming) {
                    setText(Integer.toString(roads.indexOf(arm.way) + 1));
                    setFont(getFont().deriveFont(java.awt.Font.BOLD, 16f));
                    setOpaque(true);
                    setContentAreaFilled(true);
                    setBackground(arm.equals(from) ? new Color(200, 231, 244) : Color.WHITE);
                        setBorder(arm.equals(from) ? BorderFactory.createLineBorder(new Color(27, 105, 146), 3)
                            : BorderFactory.createEmptyBorder(3, 3, 3, 3));
                } else {
                    configureRestrictionButton(this, arm, type, tr("Outgoing: {0}", roadName(arm.way)));
                    setEnabled(!data.isLocked());
                }
                setMargin(new java.awt.Insets(0, 0, 0, 0));
                addActionListener(event -> {
                    if (incoming) {
                        selectRoad(arm);
                    } else {
                        toggleRestriction(arm, type);
                    }
                });
            }
        }

        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D canvas = (Graphics2D) graphics.create();
            canvas.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int centerX = getWidth() / 2, centerY = getHeight() / 2;
            int radius = Math.max(30, Math.min(getWidth(), getHeight()) / 2 - 45);
            for (int index = 0; index < roads.size(); index++) {
                Way way = roads.get(index);
                List<Node> nodes = way.getNodes();
                int position = nodes.indexOf(via);
                for (int offset : new int[] {-1, 1}) {
                    int next = position + offset;
                    if (next < 0 || next >= nodes.size() || !nodes.get(next).isLatLonKnown() || !via.isLatLonKnown()) continue;
                    Node adjacent = nodes.get(next);
                    double east = (adjacent.lon() - via.lon()) * Math.cos(Math.toRadians(via.lat()));
                    double north = adjacent.lat() - via.lat();
                    double length = Math.hypot(east, north);
                    if (length == 0) continue;
                    int endX = centerX + (int) (radius * east / length);
                    int endY = centerY - (int) (radius * north / length);
                    RestrictionModel.Arm arm = new RestrictionModel.Arm(way, offset);
                    boolean selectedFrom = arm.equals(from);
                        canvas.setColor(selectedFrom ? new Color(34, 111, 157) : new Color(145, 153, 149));
                    canvas.setStroke(new BasicStroke(8, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    canvas.drawLine(centerX, centerY, endX, endY);
                    canvas.setColor(Color.DARK_GRAY);
                    canvas.drawString(Integer.toString(index + 1), endX + 5, endY - 5);
                }
            }
            canvas.setColor(new Color(43, 53, 49));
            canvas.fillOval(centerX - 7, centerY - 7, 14, 14);
            canvas.dispose();
        }
    }
}