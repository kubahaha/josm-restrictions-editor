package org.openstreetmap.josm.plugins.restrictionseditor;

import java.util.Arrays;
import org.openstreetmap.josm.command.AddCommand;
import org.openstreetmap.josm.command.Command;
import org.openstreetmap.josm.command.SplitWayCommand;
import org.openstreetmap.josm.data.coor.LatLon;
import org.openstreetmap.josm.data.osm.DataSet;
import org.openstreetmap.josm.data.osm.Node;
import org.openstreetmap.josm.data.osm.Relation;
import org.openstreetmap.josm.data.osm.RelationMember;
import org.openstreetmap.josm.data.osm.Way;
import org.openstreetmap.josm.spi.preferences.Config;
import org.openstreetmap.josm.data.Preferences;

public final class RestrictionModelTest {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        try {
            runTests();
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.exit(1);
        }
        System.exit(0);
    }

    private static void runTests() {
        Config.setPreferencesInstance(new Preferences());
        Node via = new Node(new LatLon(52, 21));
        Node west = new Node(new LatLon(52, 20.999));
        Node north = new Node(new LatLon(52.001, 21));
        Way from = new Way();
        from.setNodes(Arrays.asList(west, via));
        from.put("highway", "residential");
        from.put("oneway", "yes");
        Way to = new Way();
        to.setNodes(Arrays.asList(via, north));
        to.put("highway", "residential");
        DataSet data = new DataSet(via, west, north, from, to);
        RestrictionModel.Arm westArm = new RestrictionModel.Arm(from, -1);
        RestrictionModel.Arm northArm = new RestrictionModel.Arm(to, 1);
        check("no_left_turn".equals(RestrictionModel.turnType(via, westArm, northArm)), "left turn geometry");
        check("no_right_turn".equals(RestrictionModel.turnType(via, northArm, westArm)), "right turn geometry");
        check(RestrictionModel.turnType(via, westArm, westArm) == null, "same arm is not a turn");
        check(RestrictionModel.roads(via).size() == 2, "connected roads");
        check(RestrictionModel.canTravel(from, via, true), "oneway incoming");
        check(!RestrictionModel.canTravel(from, via, false), "oneway cannot leave");
        check(RestrictionModel.validate(data, via, from, to, "no_left_turn") == null, "valid turn");
        check(RestrictionModel.validate(data, via, from, from, "no_u_turn") != null, "oneway u-turn rejected");
        check(RestrictionModel.validate(data, via, to, to, "no_u_turn") == null, "two-way u-turn accepted");
        check(RestrictionModel.validate(data, via, from, to, "no_u_turn") == null, "different ways for u-turn");
        check(RestrictionModel.validate(data, via, to, to, "no_left_turn") != null, "same way for non-u-turn rejected");
        Relation relation = RestrictionModel.create(via, from, to, "no_left_turn");
        check(relation.hasTag("type", "restriction") && relation.hasTag("restriction", "no_left_turn"), "tags");
        check(relation.getMembersCount() == 3 && relation.getMember(0).getMember().equals(from)
                && relation.getMember(1).getMember().equals(via) && relation.getMember(2).getMember().equals(to), "members");
        AddCommand command = new AddCommand(data, relation);
        command.executeCommand();
        check(RestrictionModel.duplicate(via, from, to, "no_left_turn"), "duplicate detection");
        check(RestrictionModel.restrictions(via).contains(relation), "existing restriction listed");
        check(RestrictionModel.restrictions(via, westArm, northArm).contains(relation), "restriction matches arms");
        check(RestrictionModel.restrictions(via, northArm, westArm).isEmpty(), "restriction is directional");
        Relation ambiguousMatch = RestrictionModel.create(via, from, to, "no_left_turn");
        ambiguousMatch.addMember(new RelationMember("to", from));
        data.addPrimitive(ambiguousMatch);
        check(!RestrictionModel.restrictions(via, westArm, northArm).contains(ambiguousMatch),
            "multiple members are not assigned to a single button");
        data.removePrimitive(ambiguousMatch);
        command.undoCommand();
        check(!RestrictionModel.restrictions(via).contains(relation), "undone restriction not listed");
        check(!RestrictionModel.duplicate(via, from, to, "no_left_turn"), "undo");
        Way unsplit = new Way();
        unsplit.setNodes(Arrays.asList(west, via, north));
        check(!RestrictionModel.endpoint(unsplit, via), "unsplit way rejected");
        unsplit.put("highway", "residential");
        unsplit.put("name", "Test road");
        data.addPrimitive(unsplit);
        Relation route = new Relation();
        route.put("type", "route");
        route.put("route", "road");
        route.addMember(new RelationMember("", unsplit));
        data.addPrimitive(route);
        SplitWayCommand split = SplitWayCommand.splitWay(unsplit,
            SplitWayCommand.buildSplitChunks(unsplit, Arrays.asList(via)), data.getSelected(),
            SplitWayCommand.Strategy.keepFirstChunk(), SplitWayCommand.WhenRelationOrderUncertain.ABORT)
            .orElseThrow(() -> new AssertionError("split preparation"));
        check(split.getNewWays().size() == 1, "one new segment");
        Way newSegment = split.getNewWays().get(0);
        check(split.executeCommand(), "execute split");
        check(unsplit.lastNode().equals(via) && newSegment.firstNode().equals(via), "split geometry");
        check(newSegment.hasTag("name", "Test road") && route.getMembersCount() == 2, "tags and route preserved");
        split.undoCommand();
        check(unsplit.getNodesCount() == 3 && route.getMembersCount() == 1, "split undo");
        RestrictionModel.Arm before = new RestrictionModel.Arm(unsplit, -1);
        RestrictionModel.Arm after = new RestrictionModel.Arm(unsplit, 1);
        Node eastForGeometry = new Node(new LatLon(52, 21.001));
        Way straightWay = new Way();
        straightWay.setNodes(Arrays.asList(via, eastForGeometry));
        check("no_straight_on".equals(RestrictionModel.turnType(via, westArm,
            new RestrictionModel.Arm(straightWay, 1))), "straight turn geometry");
        Way overlappingWay = new Way();
        overlappingWay.setNodes(Arrays.asList(via, west));
        check("no_u_turn".equals(RestrictionModel.turnType(via, westArm, new RestrictionModel.Arm(overlappingWay, 1))),
            "u-turn between overlapping arms");
        Node outgoingNode = new Node(new LatLon(52.0003, 20.999));
        Way outgoing = new Way();
        outgoing.put("highway", "residential");
        outgoing.put("oneway", "yes");
        outgoing.setNodes(Arrays.asList(via, outgoingNode));
        data.addPrimitive(outgoingNode);
        data.addPrimitive(outgoing);
        RestrictionModel.Arm outgoingArm = new RestrictionModel.Arm(outgoing, 1);
        check("no_u_turn".equals(RestrictionModel.turnType(via, westArm, outgoingArm)),
            "u-turn from incoming to outgoing carriageway");
        Node mirroredNode = new Node(new LatLon(51.9997, 20.999));
        Way mirrored = new Way();
        mirrored.setNodes(Arrays.asList(via, mirroredNode));
        check("no_u_turn".equals(RestrictionModel.turnType(via, westArm, new RestrictionModel.Arm(mirrored, 1))),
            "u-turn on either side of incoming carriageway");
        Command carriagewayUturn = RestrictionModel.prepare(data, via, westArm, outgoingArm, "no_u_turn");
        check(carriagewayUturn.executeCommand(), "execute carriageway u-turn");
        Relation carriagewayRelation = data.getRelations().stream()
            .filter(item -> item.hasTag("restriction", "no_u_turn") && !item.isDeleted())
            .findFirst().orElseThrow(() -> new AssertionError("carriageway u-turn relation"));
        check(carriagewayRelation.getMember(0).getMember().equals(from)
            && carriagewayRelation.getMember(1).getMember().equals(via)
            && carriagewayRelation.getMember(2).getMember().equals(outgoing), "carriageway u-turn members");
        carriagewayUturn.undoCommand();
        check(carriagewayRelation.getDataSet() == null, "undo carriageway u-turn");
        unsplit.put("oneway", "yes");
        check(RestrictionModel.canTravel(before, via, true) && !RestrictionModel.canTravel(before, via, false)
            && !RestrictionModel.canTravel(after, via, true) && RestrictionModel.canTravel(after, via, false),
            "unsplit oneway directions");
        unsplit.put("oneway", "-1");
        check(!RestrictionModel.canTravel(before, via, true) && RestrictionModel.canTravel(before, via, false)
            && RestrictionModel.canTravel(after, via, true) && !RestrictionModel.canTravel(after, via, false),
            "unsplit reverse oneway directions");
        unsplit.remove("oneway");
        Command combined = RestrictionModel.prepare(data, via, before, after, "no_straight_on");
        check(unsplit.getNodesCount() == 3 && route.getMembersCount() == 1, "prepare leaves dataset unchanged");
        check(combined.executeCommand(), "execute combined command");
        Relation added = data.getRelations().stream().filter(item -> item.hasTag("restriction", "no_straight_on"))
            .findFirst().orElseThrow(() -> new AssertionError("new restriction"));
        check(added.getMember(0).getMember().equals(unsplit)
            && added.getMember(2).getWay().firstNode().equals(via)
            && !added.getMember(0).getMember().equals(added.getMember(2).getMember()), "selected split sides");
        combined.undoCommand();
        check(unsplit.getNodesCount() == 3 && route.getMembersCount() == 1 && added.getDataSet() == null, "combined undo");
        check(combined.executeCommand() && route.getMembersCount() == 2 && added.getDataSet() == data, "combined redo");
        combined.undoCommand();
        Command uturn = RestrictionModel.prepare(data, via, before, before, "no_u_turn");
        check(uturn.executeCommand(), "split u-turn");
        Relation uturnRelation = data.getRelations().stream().filter(item -> item.hasTag("restriction", "no_u_turn")
            && !item.isDeleted()).findFirst().orElseThrow(() -> new AssertionError("u-turn relation"));
        check(uturnRelation.getMember(0).getMember().equals(uturnRelation.getMember(2).getMember()), "same u-turn segment");
        uturn.undoCommand();
        Relation ambiguous = RestrictionModel.create(via, unsplit, to, "no_left_turn");
        data.addPrimitive(ambiguous);
        try {
            RestrictionModel.prepare(data, via, before, after, "no_straight_on");
            throw new AssertionError("ambiguous existing restriction accepted");
        } catch (IllegalArgumentException expected) {
            check(unsplit.getNodesCount() == 3 && route.getMembersCount() == 1, "ambiguous split unchanged");
        }
        data.removePrimitive(ambiguous);
        Relation existing = RestrictionModel.create(north, unsplit, to, "no_right_turn");
        data.addPrimitive(existing);
        Command preserve = RestrictionModel.prepare(data, via, before, after, "no_straight_on");
        check(preserve.executeCommand(), "split with existing restriction");
        Way existingFrom = existing.getMembers().stream().filter(member -> "from".equals(member.getRole()))
            .findFirst().orElseThrow(() -> new AssertionError("existing from member")).getWay();
        check(!existingFrom.equals(unsplit) && existingFrom.lastNode().equals(north), "existing restriction keeps correct segment");
        preserve.undoCommand();
        check(existing.getMember(0).getMember().equals(unsplit) && unsplit.getNodesCount() == 3,
            "undo restores existing restriction");
        data.removePrimitive(existing);
        Node east = new Node(new LatLon(52, 21.001));
        Node south = new Node(new LatLon(51.999, 21));
        data.addPrimitive(east);
        data.addPrimitive(south);
        Way other = new Way();
        other.put("highway", "residential");
        other.setNodes(Arrays.asList(south, via, east));
        data.addPrimitive(other);
        route.addMember(new RelationMember("", other));
        Relation ambiguousOther = RestrictionModel.create(via, other, to, "no_left_turn");
        data.addPrimitive(ambiguousOther);
        try {
            RestrictionModel.prepare(data, via, before, new RestrictionModel.Arm(other, 1), "no_right_turn");
            throw new AssertionError("ambiguous second split accepted");
        } catch (IllegalArgumentException expected) {
            check(route.getMembersCount() == 2 && unsplit.getNodesCount() == 3 && other.getNodesCount() == 3,
                    "failed second split rolls back first split");
        }
        data.removePrimitive(ambiguousOther);
        Command both = RestrictionModel.prepare(data, via, before, new RestrictionModel.Arm(other, 1), "no_right_turn");
        check(route.getMembersCount() == 2, "two splits rolled back after preparation");
        check(both.executeCommand() && route.getMembersCount() == 4, "shared route retains both splits");
        both.undoCommand();
        check(route.getMembersCount() == 2 && unsplit.getNodesCount() == 3 && other.getNodesCount() == 3,
            "undo both splits");
        from.put("oneway", "-1");
        check(!RestrictionModel.canTravel(from, via, true) && RestrictionModel.canTravel(from, via, false), "reverse oneway");
        data.lock();
        check(RestrictionModel.validate(data, via, from, to, "no_left_turn") != null, "locked dataset");
        System.out.println("RestrictionModelTest: OK");
    }
}