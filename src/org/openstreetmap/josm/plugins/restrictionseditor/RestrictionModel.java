package org.openstreetmap.josm.plugins.restrictionseditor;

import static org.openstreetmap.josm.tools.I18n.tr;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.openstreetmap.josm.command.AddCommand;
import org.openstreetmap.josm.command.Command;
import org.openstreetmap.josm.command.SequenceCommand;
import org.openstreetmap.josm.command.SplitWayCommand;
import org.openstreetmap.josm.data.osm.DataSet;
import org.openstreetmap.josm.data.osm.Node;
import org.openstreetmap.josm.data.osm.Relation;
import org.openstreetmap.josm.data.osm.RelationMember;
import org.openstreetmap.josm.data.osm.Way;

final class RestrictionModel {
    static final class Arm {
        final Way way;
        final int side;

        Arm(Way way, int side) {
            this.way = way;
            this.side = side;
        }

        @Override public boolean equals(Object other) {
            return other instanceof Arm && way.equals(((Arm) other).way) && side == ((Arm) other).side;
        }

        @Override public int hashCode() { return 31 * way.hashCode() + side; }
    }

    static boolean canTravel(Arm arm, Node via, boolean incoming) {
        Way way = arm.way;
        List<Node> nodes = way.getNodes();
        int position = nodes.indexOf(via);
        if (!way.isUsable() || way.isClosed() || nodes.stream().filter(via::equals).count() != 1
                || (arm.side != -1 && arm.side != 1) || position < 0
                || position + arm.side < 0 || position + arm.side >= nodes.size()) return false;
        int direction = way.isOneway();
        return direction == 0 || (incoming ? arm.side == -1 : arm.side == 1) == (direction == 1);
    }

    static Command prepare(DataSet data, Node via, Arm from, Arm to, String type) {
        if (data.isLocked() || !via.isUsable() || via.getDataSet() != data || from == null || to == null
                || from.way.getDataSet() != data || to.way.getDataSet() != data
                || !canTravel(from, via, true) || !canTravel(to, via, false)) {
            throw new IllegalArgumentException(tr("The data or selected directions are no longer available for editing."));
        }
        if (from.equals(to) && !"no_u_turn".equals(type)) {
            throw new IllegalArgumentException(tr("The same road arm can only be selected for a no U-turn restriction."));
        }
        List<Command> commands = new ArrayList<>();
        Map<Way, Way> newSegments = new LinkedHashMap<>();
        try {
            for (Way way : new Way[] {from.way, to.way}) {
                if (endpoint(way, via) || newSegments.containsKey(way)) continue;
                for (org.openstreetmap.josm.data.osm.OsmPrimitive primitive : way.getReferrers()) {
                    if (!(primitive instanceof Relation) || !primitive.isUsable()
                            || !primitive.hasTag("type", "restriction")) continue;
                    Relation relation = (Relation) primitive;
                    boolean atJunction = relation.getMembers().stream().anyMatch(member ->
                            "via".equals(member.getRole()) && via.equals(member.getMember()));
                    boolean usesWay = relation.getMembers().stream().anyMatch(member ->
                            ("from".equals(member.getRole()) || "to".equals(member.getRole()))
                                    && way.equals(member.getMember()));
                    if (atJunction && usesWay) {
                        throw new IllegalArgumentException(tr("An existing restriction does not uniquely identify the arm of the road being split. Check it before splitting."));
                    }
                }
                List<List<Node>> chunks = SplitWayCommand.buildSplitChunks(way, Collections.singletonList(via));
                if (chunks == null || chunks.size() != 2) {
                    throw new IllegalArgumentException(tr("Cannot split the road at this node."));
                }
                SplitWayCommand split = SplitWayCommand.splitWay(way, chunks, data.getSelected(),
                        SplitWayCommand.Strategy.keepFirstChunk(), SplitWayCommand.WhenRelationOrderUncertain.ABORT)
                        .orElseThrow(() -> new IllegalArgumentException(
                                tr("Cannot safely split the road. Download the missing members of its relations.")));
                if (split.getNewWays().size() != 1 || !split.executeCommand()) {
                    throw new IllegalArgumentException(tr("Cannot split the road at this node."));
                }
                commands.add(split);
                newSegments.put(way, split.getNewWays().get(0));
            }
            Way fromWay = from.side == 1 && newSegments.containsKey(from.way) ? newSegments.get(from.way) : from.way;
            Way toWay = to.side == 1 && newSegments.containsKey(to.way) ? newSegments.get(to.way) : to.way;
            String error = validate(data, via, fromWay, toWay, type);
            if (error != null) throw new IllegalArgumentException(error);
            commands.add(new AddCommand(data, create(via, fromWay, toWay, type)));
        } finally {
            for (int index = commands.size() - 1; index >= 0; index--) {
                if (commands.get(index) instanceof SplitWayCommand) commands.get(index).undoCommand();
            }
        }
        return new SequenceCommand(tr("Add turn restriction"), commands);
    }

    static List<Way> roads(Node via) {
        List<Way> roads = new ArrayList<>();
        for (Way way : via.getParentWays()) {
            if (way.isUsable() && way.hasKey("highway") && way.getNodesCount() >= 2) {
                roads.add(way);
            }
        }
        return roads;
    }

    static List<Relation> restrictions(Node via) {
        List<Relation> relations = new ArrayList<>();
        for (org.openstreetmap.josm.data.osm.OsmPrimitive primitive : via.getReferrers()) {
            if (!(primitive instanceof Relation) || !primitive.isUsable() || !primitive.hasTag("type", "restriction")) continue;
            Relation relation = (Relation) primitive;
            if (relation.getMembers().stream().anyMatch(member ->
                    "via".equals(member.getRole()) && via.equals(member.getMember()))) {
                relations.add(relation);
            }
        }
        relations.sort((first, second) -> Long.compare(first.getUniqueId(), second.getUniqueId()));
        return relations;
    }

    static boolean endpoint(Way way, Node via) {
        return way.isUsable() && !way.isClosed() && way.isFirstLastNode(via)
                && way.getNodes().stream().filter(via::equals).count() == 1;
    }

    static boolean canTravel(Way way, Node via, boolean incoming) {
        if (!endpoint(way, via)) {
            return false;
        }
        int direction = way.isOneway();
        boolean atEnd = via.equals(way.lastNode());
        return direction == 0 || (incoming ? atEnd : !atEnd) == (direction == 1);
    }

    static boolean duplicate(Node via, Way from, Way to, String type) {
        for (org.openstreetmap.josm.data.osm.OsmPrimitive primitive : via.getReferrers()) {
            if (!(primitive instanceof Relation) || !primitive.isUsable()
                    || !primitive.hasTag("type", "restriction") || !primitive.hasTag("restriction", type)) {
                continue;
            }
            Relation relation = (Relation) primitive;
            boolean hasFrom = false, hasVia = false, hasTo = false;
            for (RelationMember member : relation.getMembers()) {
                hasFrom |= "from".equals(member.getRole()) && from.equals(member.getMember());
                hasVia |= "via".equals(member.getRole()) && via.equals(member.getMember());
                hasTo |= "to".equals(member.getRole()) && to.equals(member.getMember());
            }
            if (hasFrom && hasVia && hasTo) {
                return true;
            }
        }
        return false;
    }

    static String validate(DataSet data, Node via, Way from, Way to, String type) {
        if (data.isLocked() || via.getDataSet() != data || !via.isUsable()
                || from == null || to == null || from.getDataSet() != data || to.getDataSet() != data) {
            return tr("The data is no longer available for editing.");
        }
        if (!canTravel(from, via, true) || !canTravel(to, via, false)) {
            return tr("The roads must end at the node and allow travel in the selected direction. Split the road at the node if necessary.");
        }
        if (from.equals(to) && !"no_u_turn".equals(type)) {
            return tr("The same incoming and outgoing road is only supported for a no U-turn restriction.");
        }
        if (duplicate(via, from, to, type)) {
            return tr("This restriction already exists in the downloaded data.");
        }
        return null;
    }

    static Relation create(Node via, Way from, Way to, String type) {
        Relation relation = new Relation();
        relation.put("type", "restriction");
        relation.put("restriction", type);
        relation.addMember(new RelationMember("from", from));
        relation.addMember(new RelationMember("via", via));
        relation.addMember(new RelationMember("to", to));
        return relation;
    }

    private RestrictionModel() { }
}