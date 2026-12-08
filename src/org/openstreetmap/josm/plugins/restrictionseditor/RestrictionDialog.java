package org.openstreetmap.josm.plugins.restrictionseditor;

import static org.openstreetmap.josm.tools.I18n.tr;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.Component;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import org.openstreetmap.josm.command.DeleteCommand;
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
import org.openstreetmap.josm.tools.ImageProvider;

final class RestrictionDialog extends JDialog {
    private final DataSet data;
    private final Node via;
    private final List<Way> roads;
    private RestrictionModel.Arm from;
    private RestrictionModel.Arm to;
    private final JLabel fromLabel = new JLabel(tr("Not selected"));
    private final JLabel toLabel = new JLabel(tr("Not selected"));
    private final JButton add = new JButton(tr("Add restriction"));
    private final DefaultListModel<Relation> restrictions = new DefaultListModel<>();
    private final JList<Relation> restrictionList = new JList<>(restrictions);
    private final JButton edit = new JButton(tr("Edit"));
    private final JButton delete = new JButton(tr("Delete"));
    private final JComboBox<Kind> kind = new JComboBox<>(new Kind[] {
        new Kind(tr("No left turn"), "no_left_turn"),
        new Kind(tr("No right turn"), "no_right_turn"),
        new Kind(tr("No straight on"), "no_straight_on"),
        new Kind(tr("No U-turn"), "no_u_turn"),
        new Kind(tr("Only left turn"), "only_left_turn"),
        new Kind(tr("Only right turn"), "only_right_turn"),
        new Kind(tr("Only straight on"), "only_straight_on")
    });
    private final Diagram diagram;
    private boolean disposed;
    private final DataSetListenerAdapter dataListener = new DataSetListenerAdapter(event ->
            SwingUtilities.invokeLater(() -> {
                if (!disposed) refreshRestrictions();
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
        kind.setRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                    boolean selected, boolean focus) {
                JLabel label = (JLabel) super.getListCellRendererComponent(list, value, index, selected, focus);
                label.setIcon(value instanceof Kind ? ((Kind) value).icon : null);
                return label;
            }
        });
        diagram = new Diagram();
        UndoRedoHandler.getInstance().addCommandQueueListener(historyListener);
        data.addDataSetListener(dataListener);
        MainApplication.getLayerManager().addLayerChangeListener(layerListener);
        diagram.setPreferredSize(new Dimension(560, 340));
        diagram.setBackground(new Color(245, 247, 244));
        restrictionList.setName("existing-restrictions");
        restrictionList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        restrictionList.setCellRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                    boolean selected, boolean focus) {
                JLabel label = (JLabel) super.getListCellRendererComponent(list, value, index, selected, focus);
                if (value instanceof Relation) label.setText(restrictionName((Relation) value));
                return label;
            }
        });
        restrictionList.addListSelectionListener(event -> updateRestrictionActions());
        edit.setName("edit-restriction");
        delete.setName("delete-restriction");
        edit.addActionListener(event -> editRestriction());
        delete.addActionListener(event -> deleteRestriction());
        JPanel existingActions = new JPanel();
        existingActions.add(edit);
        existingActions.add(delete);
        JPanel existing = new JPanel(new BorderLayout(0, 6));
        existing.setBorder(BorderFactory.createEmptyBorder(10, 8, 8, 10));
        existing.add(new JLabel(tr("Existing restrictions")), BorderLayout.NORTH);
        existing.add(new JScrollPane(restrictionList), BorderLayout.CENTER);
        existing.add(existingActions, BorderLayout.SOUTH);
        existing.setPreferredSize(new Dimension(310, 340));
        refreshRestrictions();
        JPanel fields = new JPanel(new GridLayout(3, 2, 8, 8));
        fields.add(new JLabel(tr("Incoming road")));
        fields.add(fromLabel);
        fields.add(new JLabel(tr("Outgoing road")));
        fields.add(toLabel);
        fields.add(new JLabel(tr("Restriction type")));
        fields.add(kind);
        JPanel buttons = new JPanel();
        add.setEnabled(false);
        add.addActionListener(event -> addRestriction());
        JButton close = new JButton(tr("Close"));
        close.addActionListener(event -> dispose());
        buttons.add(add);
        buttons.add(close);
        JPanel bottom = new JPanel(new BorderLayout(0, 10));
        bottom.setBorder(BorderFactory.createEmptyBorder(10, 12, 8, 12));
        bottom.add(fields, BorderLayout.CENTER);
        bottom.add(buttons, BorderLayout.SOUTH);
        add(diagram, BorderLayout.CENTER);
        add(existing, BorderLayout.EAST);
        add(bottom, BorderLayout.SOUTH);
        pack();
        setLocationRelativeTo(MainApplication.getMainFrame());
    }

    private void addRestriction() {
        if (from == null || to == null) {
            JOptionPane.showMessageDialog(this, tr("Select an incoming and outgoing road on the diagram."));
            return;
        }
        Kind selected = (Kind) kind.getSelectedItem();
        try {
            UndoRedoHandler.getInstance().add(RestrictionModel.prepare(data, via, from, to, selected.value));
        } catch (IllegalArgumentException exception) {
            JOptionPane.showMessageDialog(this, exception.getMessage());
        }
    }

    private void refreshDiagram() {
        from = null;
        to = null;
        fromLabel.setText(tr("Not selected"));
        toLabel.setText(tr("Not selected"));
        add.setEnabled(false);
        roads.clear();
        if (via.getDataSet() == data && via.isUsable()) roads.addAll(RestrictionModel.roads(via));
        diagram.refresh();
        refreshRestrictions();
    }

    private String restrictionName(Relation relation) {
        String type = relation.get("restriction");
        if (type == null) {
            type = relation.getKeys().entrySet().stream()
                    .filter(entry -> entry.getKey().startsWith("restriction:"))
                    .map(entry -> entry.getKey() + "=" + entry.getValue()).findFirst().orElse("restriction");
        }
        String label = type;
        for (int index = 0; index < kind.getItemCount(); index++) {
            Kind candidate = kind.getItemAt(index);
            if (candidate.value.equals(type)) label = candidate.label;
        }
        String fromName = "?", toName = "?";
        for (RelationMember member : relation.getMembers()) {
            if (!member.isWay()) continue;
            if ("from".equals(member.getRole())) fromName = restrictionRoadName(member.getWay());
            if ("to".equals(member.getRole())) toName = restrictionRoadName(member.getWay());
        }
        return "<html>" + org.openstreetmap.josm.tools.Utils.escapeReservedCharactersHTML(label)
                + " (" + relation.getUniqueId() + ")<br>"
                + org.openstreetmap.josm.tools.Utils.escapeReservedCharactersHTML(fromName) + " → "
                + org.openstreetmap.josm.tools.Utils.escapeReservedCharactersHTML(toName) + "</html>";
    }

    private String restrictionRoadName(Way way) {
        String name = way.get("name");
        if (name == null) name = way.get("highway");
        return (name == null ? tr("Road") : name) + " (" + way.getUniqueId() + ")";
    }

    private void refreshRestrictions() {
        Relation selected = restrictionList.getSelectedValue();
        restrictions.clear();
        if (via.getDataSet() == data && via.isUsable()) {
            for (Relation relation : RestrictionModel.restrictions(via)) restrictions.addElement(relation);
        }
        if (selected != null) restrictionList.setSelectedValue(selected, true);
        updateRestrictionActions();
    }

    private void updateRestrictionActions() {
        Relation selected = restrictionList.getSelectedValue();
        boolean available = selected != null && selected.getDataSet() == data && selected.isUsable() && !data.isLocked();
        edit.setEnabled(available);
        delete.setEnabled(available);
    }

    private void editRestriction() {
        Relation relation = restrictionList.getSelectedValue();
        if (relation == null || relation.getDataSet() != data || !relation.isUsable() || data.isLocked()) return;
        for (OsmDataLayer layer : MainApplication.getLayerManager().getLayersOfType(OsmDataLayer.class)) {
            if (layer.getDataSet() == data) {
                RelationEditor.getEditor(layer, relation, Collections.emptyList()).setVisible(true);
                return;
            }
        }
        JOptionPane.showMessageDialog(this, tr("The data layer is no longer available."));
    }

    private void deleteRestriction() {
        Relation relation = restrictionList.getSelectedValue();
        if (relation == null || relation.getDataSet() != data || !relation.isUsable() || data.isLocked()) return;
        if (relation.getReferrers().stream().anyMatch(primitive -> !primitive.isDeleted())) {
            JOptionPane.showMessageDialog(this, tr("Cannot delete the restriction because it is a member of another relation."));
            return;
        }
        int answer = JOptionPane.showConfirmDialog(this, tr("Delete the selected restriction?"), tr("Delete restriction"),
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (answer == JOptionPane.YES_OPTION && relation.getDataSet() == data && relation.isUsable()
                && !data.isLocked() && relation.getReferrers().stream().noneMatch(primitive -> !primitive.isDeleted())) {
            UndoRedoHandler.getInstance().add(new DeleteCommand(data, relation));
        }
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

    private void selectRoad(RestrictionModel.Arm arm, boolean incoming) {
        if (incoming) {
            from = arm;
            fromLabel.setText(roadName(arm.way));
        } else {
            to = arm;
            toLabel.setText(roadName(arm.way));
        }
        add.setEnabled(from != null && to != null);
        diagram.repaint();
    }

    private static final class Kind {
        final String label, value;
        final Icon icon;
        Kind(String label, String value) {
            this.label = label;
            this.value = value;
            String iconName = value.startsWith("no_") && !"no_u_turn".equals(value) ? value + "_red" : value;
            this.icon = new ImageProvider("presets/vehicle/restriction/turn_restrictions/" + iconName)
                    .setMaxSize(new Dimension(24, 24)).get();
        }
        @Override public String toString() { return label; }
    }

    private final class Diagram extends JPanel {
        private final List<ArrowButton> arrows = new ArrayList<>();

        Diagram() {
            setLayout(null);
            refresh();
        }

        void refresh() {
            removeAll();
            arrows.clear();
            for (Way way : roads) {
                for (int side : new int[] {-1, 1}) {
                    RestrictionModel.Arm arm = new RestrictionModel.Arm(way, side);
                    for (boolean incoming : new boolean[] {true, false}) {
                        if (RestrictionModel.canTravel(arm, via, incoming) && direction(arm) != null) {
                            ArrowButton arrow = new ArrowButton(arm, incoming);
                            arrows.add(arrow);
                            add(arrow);
                        }
                    }
                }
            }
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
            for (ArrowButton arrow : arrows) {
                Point2D.Double direction = direction(arrow.arm);
                if (direction == null) {
                    arrow.setVisible(false);
                    continue;
                }
                arrow.setVisible(true);
                int side = arrow.incoming ? -1 : 1;
                int centerX = (int) (getWidth() / 2.0 + direction.x * radius * 0.62 - direction.y * side * 21);
                int centerY = (int) (getHeight() / 2.0 + direction.y * radius * 0.62 + direction.x * side * 21);
                arrow.setBounds(centerX - 16, centerY - 16, 32, 32);
            }
        }

        private final class ArrowButton extends JButton {
            private final RestrictionModel.Arm arm;
            private final boolean incoming;

            ArrowButton(RestrictionModel.Arm arm, boolean incoming) {
                this.arm = arm;
                this.incoming = incoming;
                String action = incoming ? tr("Incoming: {0}", roadName(arm.way)) : tr("Outgoing: {0}", roadName(arm.way));
                String suffix = RestrictionModel.endpoint(arm.way, via) ? "" : (arm.side < 0 ? "-before" : "-after");
                setName((incoming ? "from-" : "to-") + arm.way.getUniqueId() + suffix);
                setToolTipText(action);
                getAccessibleContext().setAccessibleName(action);
                setIcon(new DirectionIcon(arm, incoming));
                setMargin(new java.awt.Insets(0, 0, 0, 0));
                addActionListener(event -> selectRoad(arm, incoming));
            }
        }

        private final class DirectionIcon implements Icon {
            private final RestrictionModel.Arm arm;
            private final boolean incoming;

            DirectionIcon(RestrictionModel.Arm arm, boolean incoming) {
                this.arm = arm;
                this.incoming = incoming;
            }

            @Override public int getIconWidth() { return 20; }
            @Override public int getIconHeight() { return 20; }

            @Override public void paintIcon(Component component, Graphics graphics, int x, int y) {
                Point2D.Double direction = direction(arm);
                if (direction == null) return;
                Graphics2D canvas = (Graphics2D) graphics.create();
                canvas.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                canvas.translate(x + 10, y + 10);
                canvas.rotate(Math.atan2(direction.y, direction.x) + (incoming ? Math.PI : 0));
                canvas.setColor(incoming ? new Color(34, 111, 157) : new Color(190, 83, 31));
                canvas.setStroke(new BasicStroke(2.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                canvas.drawLine(-7, 0, 7, 0);
                canvas.drawLine(7, 0, 2, -5);
                canvas.drawLine(7, 0, 2, 5);
                canvas.dispose();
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
                    boolean selectedTo = arm.equals(to);
                    canvas.setColor(selectedFrom && selectedTo ? new Color(132, 82, 155)
                            : selectedFrom ? new Color(34, 111, 157) : selectedTo ? new Color(212, 107, 48) : new Color(145, 153, 149));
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