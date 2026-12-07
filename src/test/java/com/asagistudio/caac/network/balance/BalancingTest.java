package com.asagistudio.caac.network.balance;

import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.service.Service;
import com.asagistudio.caac.network.transfer.Endpoint;
import com.asagistudio.caac.network.transfer.TransferStatus;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * The load balancer's rules on a made-up network: devices by address, each a storage, a CraftMQ, an exporter, a DHCP
 * server or another balancer.
 */
public final class BalancingTest {
    /** A device of the made-up network. */
    private static final class Node {
        final String name;
        final Service service;
        final Rows balancer;
        boolean room = true;
        int items, got;
        Node(String name, Service service, Rows balancer) {
            this.name = name;
            this.service = service;
            this.balancer = balancer;
        }
    }
    /** A balancer's rows. */
    private static final class Rows implements Balancer {
        final Endpoint[] rows = new Endpoint[8];
        final Map<Request, RoundRobin> turns = new EnumMap<>(Request.class);
        final int[] sent = new int[8];
        final TransferStatus[] states = new TransferStatus[8];
        Rows() {
            java.util.Arrays.fill(rows, Endpoint.NONE);
            for (var request : Request.values()) turns.put(request, new RoundRobin());
        }
        @Override public int rows() { return 8; }
        @Override public Endpoint destination(int row) { return rows[row]; }
        @Override public RoundRobin turn(Request request) { return turns.get(request); }
        @Override public void served(int row) { sent[row]++; states[row] = TransferStatus.SENDING; }
        @Override public void observed(int row, TransferStatus status) { states[row] = status; }
    }

    private final Map<String, Node> nodes = new HashMap<>();
    private int reaches;
    private int next = 1;

    private Endpoint add(Node node) {
        var address = "10.0.0." + next++;
        nodes.put(address, node);
        return Endpoint.of(Ipv4Address.parse(address).orElseThrow(), 0);
    }
    private Node device(String name, Service service) { return new Node(name, service, null); }
    private Node balancer(String name) { return new Node(name, Service.BALANCER, new Rows()); }
    /** Points the rows of {@code balancer} at {@code destinations}, in order, and answers it. */
    private Node rows(Node balancer, Node... destinations) {
        for (int i = 0; i < destinations.length; i++) balancer.balancer.rows[i] = endpointOf(destinations[i]);
        return balancer;
    }
    private Endpoint endpointOf(Node node) {
        for (var e : nodes.entrySet()) if (e.getValue() == node) return Endpoint.of(Ipv4Address.parse(e.getKey()).orElseThrow(), 0);
        return add(node);
    }

    private final Balancing.Network<String, Node> network = (from, destination, request) -> {
        reaches++;
        var node = nodes.get(destination.text());
        if (node == null) return new Balancing.Reach.Refused<>(TransferStatus.UNREACHABLE);
        if (node.service == Service.BALANCER) return new Balancing.Reach.Behind<>(node.name, node.balancer);
        if (!request.answeredBy(node.service)) return new Balancing.Reach.Refused<>(request.wrongKind());
        return new Balancing.Reach.Leaf<>(node);
    };

    /** Sends one item to {@code balancer}: answers whether some row took it. */
    private Answer send(Node balancer, boolean commit) {
        return Balancing.serve(network, balancer.name, balancer.balancer, Request.SEND, commit, leaf -> {
            if (!leaf.room) return Answer.refuse(TransferStatus.FULL);
            if (commit) leaf.got++;
            return Answer.DONE;
        });
    }
    private Answer take(Node balancer) {
        return Balancing.serve(network, balancer.name, balancer.balancer, Request.TAKE, true, leaf -> {
            if (leaf.items == 0) return Answer.refuse(TransferStatus.IDLE);
            leaf.items--;
            leaf.got++;
            return Answer.DONE;
        });
    }
    private Answer read(Node balancer) {
        return Balancing.serve(network, balancer.name, balancer.balancer, Request.READ, true, leaf -> {
            if (leaf.items == 0) return Answer.refuse(TransferStatus.IDLE);
            leaf.items--;
            leaf.got++;
            return Answer.DONE;
        });
    }
    private static List<Integer> got(Node... nodes) {
        var counts = new ArrayList<Integer>();
        for (var node : nodes) counts.add(node.got);
        return counts;
    }

    @Test
    public void sendsShareItemsOutEvenly() {
        var kilns = new Node[8];
        for (int i = 0; i < 8; i++) kilns[i] = device("kiln" + i, Service.EXPORTER);
        var lb = rows(balancer("lb"), kilns);
        for (int i = 0; i < 24; i++) assertTrue(send(lb, true).done());
        assertEquals(List.of(3, 3, 3, 3, 3, 3, 3, 3), got(kilns));
        assertEquals(3, lb.balancer.sent[5]);
    }

    @Test
    public void aFullRowIsPassedOverAndTheOthersGoOn() {
        var a = device("a", Service.STORAGE);
        var b = device("b", Service.STORAGE);
        var c = device("c", Service.STORAGE);
        var lb = rows(balancer("lb"), a, b, c);
        b.room = false;
        for (int i = 0; i < 4; i++) assertTrue(send(lb, true).done());
        assertEquals(List.of(2, 0, 2), got(a, b, c));
        assertEquals("the full row says so", TransferStatus.FULL, lb.balancer.states[1]);
        b.room = true;
        // Not made up for: the next item goes where the turn is (a), then b on its turn.
        send(lb, true);
        send(lb, true);
        assertEquals(List.of(3, 1, 2), got(a, b, c));
    }

    @Test
    public void onlyWhenNoRowCanTakeItDoesTheBalancerSayNo() {
        var a = device("a", Service.STORAGE);
        var b = device("b", Service.EXPORTER);
        var lb = rows(balancer("lb"), a, b);
        lb.balancer.rows[3] = Endpoint.of(Ipv4Address.parse("10.9.9.9").orElseThrow(), 0);
        a.room = b.room = false;
        var answer = send(lb, true);
        assertFalse(answer.done());
        assertEquals("all full or unreachable: full first", TransferStatus.FULL, answer.status());
        assertEquals(TransferStatus.UNREACHABLE, lb.balancer.states[3]);
        assertEquals("nothing moved, the turn stays", 0, lb.balancer.turn(Request.SEND).next());
        assertEquals(0, lb.balancer.sent[0] + lb.balancer.sent[1]);
    }

    @Test
    public void askingWhetherARowHasRoomMovesNothing() {
        var a = device("a", Service.CRAFTMQ);
        var b = device("b", Service.CRAFTMQ);
        var lb = rows(balancer("lb"), a, b);
        assertTrue(send(lb, false).done());
        assertTrue(send(lb, false).done());
        assertEquals(List.of(0, 0), got(a, b));
        assertEquals(0, lb.balancer.turn(Request.SEND).next());
        assertEquals(0, lb.balancer.sent[0]);
        // A consumer asks first, then sends: the item goes to the row it was told had room.
        a.room = false;
        assertTrue(send(lb, false).done());
        assertTrue(send(lb, true).done());
        assertEquals(List.of(0, 1), got(a, b));
    }

    @Test
    public void rowsOfAnotherKindAreSkippedForEachRequest() {
        // A storage, a CraftMQ, an exporter, a DHCP server and another balancer (with a storage) in one balancer.
        var storage = device("storage", Service.STORAGE);
        var queue = device("queue", Service.CRAFTMQ);
        var exporter = device("exporter", Service.EXPORTER);
        var dhcp = device("dhcp", Service.DHCP);
        var behind = device("behind", Service.STORAGE);
        var inner = rows(balancer("inner"), behind);
        var lb = rows(balancer("lb"), storage, queue, exporter, dhcp, inner);

        // Sending: every row that takes items, in turn; DHCP takes none and is passed over without counting as trouble.
        for (int i = 0; i < 8; i++) assertTrue(send(lb, true).done());
        assertEquals(List.of(2, 2, 2, 0, 2), got(storage, queue, exporter, dhcp, behind));
        assertNull("a row of another kind is no trouble", lb.balancer.states[3]);

        // Taking: only the storages, the one behind the other balancer too.
        for (var node : List.of(storage, queue, exporter, dhcp, behind)) { node.got = 0; node.items = 5; }
        for (int i = 0; i < 4; i++) assertTrue(take(lb).done());
        assertEquals(List.of(2, 0, 0, 0, 2), got(storage, queue, exporter, dhcp, behind));

        // Reading: only the CraftMQ.
        for (var node : List.of(storage, queue, exporter, dhcp, behind)) node.got = 0;
        for (int i = 0; i < 3; i++) assertTrue(read(lb).done());
        assertEquals(List.of(0, 3, 0, 0, 0), got(storage, queue, exporter, dhcp, behind));
    }

    @Test
    public void eachKindOfRequestKeepsItsOwnTurn() {
        var a = device("a", Service.STORAGE);
        var b = device("b", Service.STORAGE);
        var lb = rows(balancer("lb"), a, b);
        a.items = b.items = 10;
        send(lb, true);
        assertEquals("sending to a does not move taking's turn", 0, lb.balancer.turn(Request.TAKE).next());
        take(lb);
        assertEquals(1, lb.balancer.turn(Request.SEND).next());
        assertEquals(1, lb.balancer.turn(Request.TAKE).next());
        assertEquals("a took the sent item and gave one", List.of(2, 0), got(a, b));
    }

    @Test
    public void takingSkipsEmptyStoragesAndDoesNothingWhenAllAreEmpty() {
        var a = device("a", Service.STORAGE);
        var b = device("b", Service.STORAGE);
        var c = device("c", Service.STORAGE);
        var lb = rows(balancer("lb"), a, b, c);
        a.items = 1;
        c.items = 2;
        for (int i = 0; i < 3; i++) assertTrue(take(lb).done());
        assertEquals(List.of(1, 0, 2), got(a, b, c));
        var answer = take(lb);
        assertFalse(answer.done());
        assertEquals("all empty: nothing to send", TransferStatus.IDLE, answer.status());
    }

    @Test
    public void aBalancerBehindARowIsSkippedOnlyWhenAllBehindItRefuse() {
        var x = device("x", Service.STORAGE);
        var y = device("y", Service.STORAGE);
        var z = device("z", Service.STORAGE);
        var inner = rows(balancer("inner"), x, y);
        var outer = rows(balancer("outer"), inner, z);
        // Evenly per row of the outer balancer: half to z, half shared by x and y.
        for (int i = 0; i < 8; i++) assertTrue(send(outer, true).done());
        assertEquals(List.of(2, 2, 4), got(x, y, z));
        // One behind the inner balancer is full: the inner one still takes.
        x.room = false;
        for (int i = 0; i < 2; i++) send(outer, true);
        assertEquals(List.of(2, 3, 5), got(x, y, z));
        // All behind it are full: the outer balancer passes its row over.
        y.room = false;
        for (int i = 0; i < 2; i++) send(outer, true);
        assertEquals(List.of(2, 3, 7), got(x, y, z));
        assertEquals(TransferStatus.FULL, outer.balancer.states[0]);
    }

    @Test
    public void aLoopIsFoundAndNotFollowed() {
        var a = balancer("a");
        var b = balancer("b");
        var leaf = device("leaf", Service.STORAGE);
        rows(a, b);
        rows(b, a, leaf);
        leaf.room = false;
        reaches = 0;
        var answer = send(a, true);
        assertFalse(answer.done());
        assertEquals("b's way back to a is a loop", TransferStatus.LOOP, b.balancer.states[0]);
        assertTrue("finished without going round and round: " + reaches, reaches < 10);
        // a's only row leads to b, whose leaf row is sound: the row is not all loop. b's row back to a is.
        assertNull(Balancing.shape(network, "a", a.balancer.rows[0]));
        assertEquals(TransferStatus.LOOP, Balancing.shape(network, "b", b.balancer.rows[0]));
        assertNull(Balancing.shape(network, "b", b.balancer.rows[1]));
        // With room at the leaf, the loop is passed over and the item gets there.
        leaf.room = true;
        assertTrue(send(a, true).done());
        assertEquals(1, leaf.got);
    }

    @Test
    public void balancersStandSixteenDeepAtMost() {
        var leaf = device("leaf", Service.STORAGE);
        var chain = new ArrayList<Node>();
        for (int i = 0; i < 17; i++) chain.add(balancer("lb" + i));
        for (int i = 0; i < 16; i++) rows(chain.get(i), chain.get(i + 1));
        rows(chain.get(16), leaf);
        // From lb1, sixteen balancers stand in the chain: the item gets through.
        assertTrue(send(chain.get(1), true).done());
        assertNull(Balancing.shape(network, "lb1", chain.get(1).balancer.rows[0]));
        // From lb0 they are seventeen: too deep.
        var answer = send(chain.get(0), true);
        assertFalse(answer.done());
        assertEquals(TransferStatus.TOO_DEEP, answer.status());
        assertEquals(TransferStatus.TOO_DEEP, Balancing.shape(network, "lb0", chain.get(0).balancer.rows[0]));
    }

    @Test
    public void aBalancerCutOffDeepServesWhenReachedByAShorterWay() {
        // e's first row is a long way to x: fourteen balancers, so x stands sixteen deep and y behind it would be a
        // seventeenth. Its second row goes to x at once, where y and the storage behind it are in reach.
        var storage = device("storage", Service.STORAGE);
        var y = rows(balancer("y"), storage);
        var x = rows(balancer("x"), y);
        var chain = new ArrayList<Node>();
        for (int i = 0; i < 14; i++) chain.add(balancer("c" + i));
        for (int i = 0; i < 13; i++) rows(chain.get(i), chain.get(i + 1));
        rows(chain.get(13), x);
        var e = rows(balancer("e"), chain.get(0), x);
        var answer = send(e, true);
        assertTrue("x is cut off on the long way only: " + answer.status(), answer.done());
        assertEquals(1, storage.got);
        assertEquals(List.of(0, 1), List.of(e.balancer.sent[0], e.balancer.sent[1]));
        // The same again: the turn starts at the long way, and the short way serves once more.
        assertTrue(send(e, true).done());
        assertEquals(2, storage.got);
        assertNull("the long way is not all too deep", Balancing.shape(network, "e", e.balancer.rows[1]));
    }

    @Test
    public void aBalancerLoopingOnItselfEverywayStopsInTime() {
        // Sixteen balancers, every row of each on another: ways through them without end, yet each balancer is entered
        // at most once for each depth it can be reached with.
        var mesh = new ArrayList<Node>();
        for (int i = 0; i < 16; i++) mesh.add(balancer("m" + i));
        for (int i = 0; i < 16; i++) for (int row = 0; row < 8; row++) mesh.get(i).balancer.rows[row] = endpointOf(mesh.get((i + row + 1) % 16));
        reaches = 0;
        var answer = send(mesh.get(0), true);
        assertFalse(answer.done());
        assertTrue("bounded: " + reaches, reaches <= (Trail.MAX_DEPTH * 16 + 1) * 8);
    }

    @Test
    public void aMeshInTheFirstRowLeavesTheNextRowToServe() {
        // The entrance's first row is LB1, its second LB10. LB1 to LB9 each point their eight rows at the other eight, in
        // order; LB10's one row is a storage with room.
        var storage = device("storage", Service.STORAGE);
        var mesh = new ArrayList<Node>();
        for (int i = 1; i <= 9; i++) mesh.add(balancer("lb" + i));
        for (var lb : mesh) {
            int row = 0;
            for (var other : mesh) if (other != lb) lb.balancer.rows[row++] = endpointOf(other);
        }
        var lb10 = rows(balancer("lb10"), storage);
        var entrance = rows(balancer("entrance"), mesh.get(0), lb10);
        for (int i = 1; i <= 2; i++) {
            reaches = 0;
            var answer = send(entrance, true);
            assertTrue("send " + i + ": " + answer.status(), answer.done());
            assertEquals(i, storage.got);
            assertTrue("each balancer at most once for each depth: " + reaches, reaches <= (Trail.MAX_DEPTH * 10 + 1) * 8);
        }
        assertEquals(List.of(0, 2), List.of(entrance.balancer.sent[0], entrance.balancer.sent[1]));
        assertEquals(TransferStatus.LOOP, entrance.balancer.states[0]);
    }

    @Test
    public void aLargeRandomMeshEndsSoonAndFindsTheStorageWhenThereIsAWay() {
        var random = new java.util.Random(35);
        for (int round = 0; round < 50; round++) {
            nodes.clear();
            next = 1;
            var storage = device("storage", Service.STORAGE);
            var mesh = new ArrayList<Node>();
            for (int i = 0; i < 30; i++) mesh.add(balancer("m" + i));
            for (var lb : mesh) {
                int count = 1 + random.nextInt(8);
                for (int row = 0; row < count; row++) lb.balancer.rows[row] = endpointOf(mesh.get(random.nextInt(30)));
            }
            // One balancer has the storage on one of its rows.
            var holder = mesh.get(random.nextInt(30));
            holder.balancer.rows[random.nextInt(8)] = endpointOf(storage);
            var entrance = mesh.get(0);
            reaches = 0;
            var answer = send(entrance, true);
            assertTrue("round " + round + ": " + reaches + " reaches", reaches <= (Trail.MAX_DEPTH * 30 + 1) * 8);
            assertEquals("round " + round, withinReach(entrance, storage), answer.done());
        }
    }
    /** Whether {@code target} lies within sixteen balancers of {@code from}, counted along the shortest way. */
    private boolean withinReach(Node from, Node target) {
        var depth = new HashMap<Node, Integer>();
        var queue = new java.util.ArrayDeque<Node>();
        depth.put(from, 1);
        queue.add(from);
        while (!queue.isEmpty()) {
            var lb = queue.poll();
            for (var row : lb.balancer.rows) {
                var node = nodes.get(row.text());
                if (node == target) return true;
                if (node == null || node.balancer == null || depth.containsKey(node) || depth.get(lb) >= Trail.MAX_DEPTH) continue;
                depth.put(node, depth.get(lb) + 1);
                queue.add(node);
            }
        }
        return false;
    }

    /** A, B, C, D: every row of A on B, of B on C, of C on D, and D's one row back to A. */
    private Node heavyLoop() {
        var a = balancer("a");
        var b = balancer("b");
        var c = balancer("c");
        var d = balancer("d");
        java.util.Arrays.fill(a.balancer.rows, endpointOf(b));
        java.util.Arrays.fill(b.balancer.rows, endpointOf(c));
        java.util.Arrays.fill(c.balancer.rows, endpointOf(d));
        rows(d, a);
        return a;
    }

    @Test
    public void aLoopInTheFirstRowLeavesTheNextRowToServe() {
        // The entrance's first row leads into A, B, C, D, which loop back to A every way; its second row is E, in front of
        // a storage with room.
        var storage = device("storage", Service.STORAGE);
        var e = rows(balancer("e"), storage);
        var entrance = rows(balancer("entrance"), heavyLoop(), e);
        for (int i = 1; i <= 2; i++) {
            reaches = 0;
            var answer = send(entrance, true);
            assertTrue("send " + i + ": " + answer.status(), answer.done());
            assertEquals(i, storage.got);
            assertTrue("each balancer of the loop is asked once: " + reaches, reaches <= 4 * 8 + 4);
        }
        assertEquals(List.of(0, 2), List.of(entrance.balancer.sent[0], entrance.balancer.sent[1]));
        assertEquals(TransferStatus.LOOP, entrance.balancer.states[0]);
    }

    @Test
    public void aLoopInAnInnerBalancersFirstRowLeavesItsNextRowToServe() {
        // The same loop one balancer further in: the entrance's one row is X, whose first row leads into the loop and
        // whose second is the storage.
        var storage = device("storage", Service.STORAGE);
        var x = rows(balancer("x"), heavyLoop(), storage);
        var entrance = rows(balancer("entrance"), x);
        for (int i = 1; i <= 2; i++) {
            var answer = send(entrance, true);
            assertTrue("send " + i + ": " + answer.status(), answer.done());
            assertEquals(i, storage.got);
        }
        assertEquals(List.of(0, 2), List.of(x.balancer.sent[0], x.balancer.sent[1]));
    }

    @Test
    public void aLoopInAnInnerBalancersFirstRowLeavesItsNextBalancerToServe() {
        // As above, but X's second row is a balancer F in front of the storage: F is entered after the loop, so the loop
        // must not have used up the request's balancers.
        var storage = device("storage", Service.STORAGE);
        var f = rows(balancer("f"), storage);
        var x = rows(balancer("x"), heavyLoop(), f);
        var entrance = rows(balancer("entrance"), x);
        for (int i = 1; i <= 2; i++) {
            var answer = send(entrance, true);
            assertTrue("send " + i + ": " + answer.status(), answer.done());
            assertEquals(i, storage.got);
        }
        assertEquals(List.of(0, 2), List.of(x.balancer.sent[0], x.balancer.sent[1]));
    }

    @Test
    public void balancersReachedAgainAreAskedOnce() {
        // Sixteen balancers, each with all eight rows on the next: asked naively, the full leaf would be asked 8^15 times.
        var leaf = device("leaf", Service.STORAGE);
        leaf.room = false;
        var chain = new ArrayList<Node>();
        for (int i = 0; i < 16; i++) chain.add(balancer("lb" + i));
        for (int i = 0; i < 15; i++) {
            var next = endpointOf(chain.get(i + 1));
            java.util.Arrays.fill(chain.get(i).balancer.rows, next);
        }
        rows(chain.get(15), leaf);
        reaches = 0;
        assertFalse(send(chain.get(0), true).done());
        assertTrue("each balancer asks its rows once: " + reaches, reaches <= 16 * 8);
    }

    @Test
    public void whatABalancerSaysWhenNoRowServes() {
        assertEquals(TransferStatus.NO_TARGET, Answer.none(List.of()).status());
        assertEquals(TransferStatus.FULL, Answer.none(List.of(Answer.refuse(TransferStatus.UNREACHABLE), Answer.past(TransferStatus.FULL))).status());
        assertEquals(TransferStatus.IDLE, Answer.none(List.of(Answer.refuse(TransferStatus.NAME_NOT_FOUND), Answer.refuse(TransferStatus.IDLE))).status());
        assertEquals(TransferStatus.NAME_NOT_FOUND, Answer.none(List.of(Answer.refuse(TransferStatus.NOT_STORAGE),
                Answer.refuse(TransferStatus.NAME_NOT_FOUND))).status());
        assertEquals(TransferStatus.NOT_STORAGE, Answer.none(List.of(Answer.refuse(TransferStatus.NOT_STORAGE))).status());
        assertFalse("what lies past a row is not the row's trouble", Answer.none(List.of(Answer.past(TransferStatus.FULL))).aboutRow());
    }
}
