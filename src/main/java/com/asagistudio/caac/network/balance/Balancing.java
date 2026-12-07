package com.asagistudio.caac.network.balance;

import com.asagistudio.caac.network.transfer.Endpoint;
import com.asagistudio.caac.network.transfer.TransferStatus;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * How a load balancer shares out one request: it offers it to its rows in turn ({@link RoundRobin}), from the row
 * after the one that served last, until one serves. A row that cannot serve (full, unreachable, a name that stands for
 * nothing, no application, no power, or a device of another kind) is passed over; only when no row serves does the
 * balancer answer "no". A row may point at another balancer, which shares the request out among its own rows and
 * answers "no" only when all of them do; balancers stand {@link Trail#MAX_DEPTH} deep at most, and one that is reached
 * again closes a loop and is not entered.
 *
 * <p>The world is reached through a {@link Network}, so the rules can be checked without one.
 */
public final class Balancing {
    private Balancing() {}

    /** What a row's destination is, seen from the balancer at {@code from}, for one kind of request. */
    public sealed interface Reach<K, L> {
        /** The row cannot answer: why ({@link Request#wrongKind()} for a device of another kind). */
        record Refused<K, L>(TransferStatus status) implements Reach<K, L> {}
        /** The row points at another balancer, at {@code station}. */
        record Behind<K, L>(K station, Balancer balancer) implements Reach<K, L> {}
        /** The row reaches an application that answers the request itself. */
        record Leaf<K, L>(L leaf) implements Reach<K, L> {}
    }

    /** Finds what an endpoint names, seen from a balancer at a station {@code K}; leaves are {@code L}. */
    @FunctionalInterface
    public interface Network<K, L> {
        Reach<K, L> reach(K from, Endpoint destination, Request request);
    }

    /**
     * How many balancers one request may enter in all, counting each time one is entered again by another way. A
     * balancer that could not serve is asked once, so a sound set-up stays far below this; it bounds the work of one
     * that loops back on itself many times over, where an answer that hangs on the way taken cannot be kept.
     */
    static final int MAX_ENTRIES = 256;

    /**
     * One request on its way through the balancers: what is asked, the balancers already found unable to serve, how
     * many balancers it has entered, and how many answers so far hung on the way taken (a loop, too deep, or the
     * entries used up).
     */
    private static final class Run<K, L> {
        final Network<K, L> network;
        final Request request;
        final boolean commit;
        final Function<L, Answer> leaf;
        final Map<K, Answer> refused = new HashMap<>();
        int entries;
        int boundToWay;
        Run(Network<K, L> network, Request request, boolean commit, Function<L, Answer> leaf) {
            this.network = network;
            this.request = request;
            this.commit = commit;
            this.leaf = leaf;
        }
        /** A refusal that holds only for the way taken: from another way, the same balancer may serve. */
        Answer boundToWay(TransferStatus status) {
            boundToWay++;
            return Answer.refuse(status);
        }
    }

    /**
     * Shares out one {@code request} from the balancer {@code balancer} at {@code station}: {@code leaf} tries an
     * application the request reached and answers whether it served. With {@code commit} the request is carried out:
     * the turn moves on and the row that served counts it. Without, it only asks whether a row would serve, and
     * {@code leaf} must change nothing.
     */
    public static <K, L> Answer serve(Network<K, L> network, K station, Balancer balancer, Request request, boolean commit,
                                      Function<L, Answer> leaf) {
        return serve(new Run<>(network, request, commit, leaf), station, balancer, Trail.start(station));
    }

    private static <K, L> Answer serve(Run<K, L> run, K station, Balancer balancer, Trail<K> trail) {
        var refusals = new ArrayList<Answer>();
        int served = balancer.turn(run.request).pick(balancer.rows(), row -> {
            var destination = balancer.destination(row);
            if (!destination.set()) return false;
            var answer = row(run, station, destination, trail);
            if (answer.done()) return true;
            if (answer.aboutRow() && !Request.wrongKind(answer.status())) balancer.observed(row, answer.status());
            refusals.add(answer);
            return false;
        }, run.commit);
        if (served < 0) return Answer.none(refusals);
        if (run.commit) balancer.served(served);
        else balancer.observed(served, TransferStatus.SENDING);
        return Answer.DONE;
    }

    /**
     * Whether every way behind a row of the balancer at {@code station} closes a loop (leads back to a balancer on the
     * way) or stands deeper than {@link Trail#MAX_DEPTH}: {@link TransferStatus#LOOP} or {@link TransferStatus#TOO_DEEP}
     * (the first found), or null when some way does neither. A row whose balancer has one row that loops and another
     * that reaches a storage is sound: items go by the storage, and the looping row is shown on that balancer's own
     * screen. Only the balancers are followed, so the screen can tell before any item moves.
     */
    public static <K, L> TransferStatus shape(Network<K, L> network, K station, Endpoint destination) {
        return shape(network, station, destination, Trail.start(station), new java.util.HashSet<>(), new int[] {MAX_ENTRIES});
    }
    private static <K, L> TransferStatus shape(Network<K, L> network, K from, Endpoint destination, Trail<K> trail, java.util.Set<K> sound,
                                               int[] entries) {
        if (!(network.reach(from, destination, Request.SEND) instanceof Reach.Behind<K, L> behind)) return null;
        var entry = trail.enter(behind.station());
        if (entry.step() == Trail.Step.LOOP) return TransferStatus.LOOP;
        if (entry.step() == Trail.Step.TOO_DEEP) return TransferStatus.TOO_DEEP;
        // A balancer already found to have a sound way has one from here too. Past the bound, call it sound: the screen
        // warns only of what it is sure of.
        if (sound.contains(behind.station()) || entries[0]-- <= 0) return null;
        var balancer = behind.balancer();
        TransferStatus first = null;
        for (int row = 0; row < balancer.rows(); row++) {
            var next = balancer.destination(row);
            if (!next.set()) continue;
            var found = shape(network, behind.station(), next, entry.trail(), sound, entries);
            if (found == null) {
                sound.add(behind.station());
                return null;
            }
            if (first == null) first = found;
        }
        if (first == null) sound.add(behind.station());
        return first;
    }

    /** What one row answers: through the balancer behind it, or from the application it reaches. */
    private static <K, L> Answer row(Run<K, L> run, K station, Endpoint destination, Trail<K> trail) {
        return switch (run.network.reach(station, destination, run.request)) {
            case Reach.Refused<K, L> refused -> Answer.refuse(refused.status());
            case Reach.Leaf<K, L> leaf -> run.leaf.apply(leaf.leaf());
            case Reach.Behind<K, L> behind -> {
                var entry = trail.enter(behind.station());
                if (entry.step() == Trail.Step.LOOP) yield run.boundToWay(TransferStatus.LOOP);
                if (entry.step() == Trail.Step.TOO_DEEP) yield run.boundToWay(TransferStatus.TOO_DEEP);
                // A balancer that could not serve this request answers the same when reached again by another row:
                // asking it once keeps balancers behind balancers from being asked over and over.
                var known = run.refused.get(behind.station());
                if (known != null) yield known;
                if (run.entries >= MAX_ENTRIES) yield run.boundToWay(TransferStatus.TOO_DEEP);
                run.entries++;
                int bound = run.boundToWay;
                var answer = serve(run, behind.station(), behind.balancer(), entry.trail());
                // Behind the row nothing served: the row says what its rows said (all full, all unreachable...). That
                // is kept only when no refusal behind it hung on the way taken: a balancer cut off sixteen deep, or by a
                // loop through one on this way, may still serve when reached by a shorter way or another one.
                if (!answer.done() && run.boundToWay == bound) run.refused.put(behind.station(), answer);
                yield answer;
            }
        };
    }
}
