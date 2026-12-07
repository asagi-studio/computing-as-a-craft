package com.asagistudio.caac.network.balance;

import com.asagistudio.caac.network.transfer.Endpoint;
import com.asagistudio.caac.network.transfer.TransferStatus;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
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
     * balancer that could not serve is asked again only when what its refusal hung on has changed, so even a set-up full
     * of loops stays far below this; it is a safety net.
     */
    static final int MAX_ENTRIES = 256;

    /**
     * Why a balancer could not serve, and what that hangs on, so that it is asked again only when that may have changed:
     * {@code loopsTo}, the balancers on the way above it that its rows led back to (a loop holds while they are still on
     * the way); {@code deepFrom}, where it stood when a row behind it was cut off sixteen deep (it is cut off as well or
     * worse when it stands there or deeper), or 0 when none was. A refusal behind which the entries ran out is not kept.
     */
    private record Refusal<K>(Answer answer, Set<K> loopsTo, int deepFrom) {
        boolean holdsAt(Trail<K> way) {
            return way.stations().containsAll(loopsTo) && way.depth() >= deepFrom;
        }
    }

    /** What the refusals under one balancer being asked hung on, gathered while its rows are asked. */
    private static final class Frame<K> {
        final Set<K> loopsTo = new HashSet<>();
        boolean deep, exhausted;
    }

    /** One request on its way through the balancers: what is asked, the refusals found so far, and the work done. */
    private static final class Run<K, L> {
        final Network<K, L> network;
        final Request request;
        final boolean commit;
        final Function<L, Answer> leaf;
        final Map<K, Refusal<K>> refused = new HashMap<>();
        final ArrayDeque<Frame<K>> frames = new ArrayDeque<>();
        int entries;
        Run(Network<K, L> network, Request request, boolean commit, Function<L, Answer> leaf) {
            this.network = network;
            this.request = request;
            this.commit = commit;
            this.leaf = leaf;
            frames.push(new Frame<>());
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
                var frame = run.frames.peek();
                var entry = trail.enter(behind.station());
                if (entry.step() == Trail.Step.LOOP) {
                    frame.loopsTo.add(behind.station());
                    yield Answer.refuse(TransferStatus.LOOP);
                }
                if (entry.step() == Trail.Step.TOO_DEEP) {
                    frame.deep = true;
                    yield Answer.refuse(TransferStatus.TOO_DEEP);
                }
                // A balancer that could not serve this request answers the same when reached again, as long as what
                // its refusal hung on still holds: asking it once keeps balancers behind balancers, loops among them
                // included, from being asked over and over.
                var known = run.refused.get(behind.station());
                if (known != null && known.holdsAt(trail)) {
                    frame.loopsTo.addAll(known.loopsTo());
                    frame.deep |= known.deepFrom() > 0;
                    yield known.answer();
                }
                if (run.entries >= MAX_ENTRIES) {
                    frame.exhausted = true;
                    yield Answer.refuse(TransferStatus.TOO_DEEP);
                }
                run.entries++;
                var inner = new Frame<K>();
                run.frames.push(inner);
                var answer = serve(run, behind.station(), behind.balancer(), entry.trail());
                run.frames.pop();
                if (answer.done()) yield answer;
                // Behind the row nothing served: the row says what its rows said (all full, all unreachable...). A loop
                // back to this balancer or one behind it holds wherever it is reached from; one to a balancer above
                // it holds while that one is on the way. A row cut off sixteen deep may serve when reached by a shorter
                // way.
                var loopsTo = new HashSet<K>(inner.loopsTo);
                loopsTo.retainAll(trail.stations());
                if (!inner.exhausted) run.refused.put(behind.station(), new Refusal<>(answer, Set.copyOf(loopsTo), inner.deep ? trail.depth() : 0));
                frame.loopsTo.addAll(loopsTo);
                frame.deep |= inner.deep;
                frame.exhausted |= inner.exhausted;
                yield answer;
            }
        };
    }
}
