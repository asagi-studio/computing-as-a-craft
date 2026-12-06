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

    /** One request on its way through the balancers: what is asked, and the balancers already found unable to serve. */
    private record Run<K, L>(Network<K, L> network, Request request, boolean commit, Function<L, Answer> leaf, Map<K, Answer> refused) {}

    /**
     * Shares out one {@code request} from the balancer {@code balancer} at {@code station}: {@code leaf} tries an
     * application the request reached and answers whether it served. With {@code commit} the request is carried out:
     * the turn moves on and the row that served counts it. Without, it only asks whether a row would serve, and
     * {@code leaf} must change nothing.
     */
    public static <K, L> Answer serve(Network<K, L> network, K station, Balancer balancer, Request request, boolean commit,
                                      Function<L, Answer> leaf) {
        return serve(new Run<>(network, request, commit, leaf, new HashMap<>()), station, balancer, Trail.start(station));
    }

    private static <K, L> Answer serve(Run<K, L> run, K station, Balancer balancer, Trail<K> trail) {
        var refusals = new ArrayList<Answer>();
        int served = balancer.turn(run.request()).pick(balancer.rows(), row -> {
            var destination = balancer.destination(row);
            if (!destination.set()) return false;
            var answer = row(run, station, destination, trail);
            if (answer.done()) return true;
            if (answer.aboutRow() && !Request.wrongKind(answer.status())) balancer.observed(row, answer.status());
            refusals.add(answer);
            return false;
        }, run.commit());
        if (served < 0) return Answer.none(refusals);
        if (run.commit()) balancer.served(served);
        else balancer.observed(served, TransferStatus.SENDING);
        return Answer.DONE;
    }

    /**
     * Whether the balancers behind a row of the balancer at {@code station} close a loop (one of them leads back to a
     * balancer on the way) or stand deeper than {@link Trail#MAX_DEPTH}: {@link TransferStatus#LOOP}, {@link
     * TransferStatus#TOO_DEEP}, or null when they do neither. Only the balancers are followed, so the screen can tell
     * before any item moves.
     */
    public static <K, L> TransferStatus shape(Network<K, L> network, K station, Endpoint destination) {
        return shape(network, station, destination, Trail.start(station), new java.util.HashSet<>());
    }
    private static <K, L> TransferStatus shape(Network<K, L> network, K from, Endpoint destination, Trail<K> trail, java.util.Set<K> clean) {
        if (!(network.reach(from, destination, Request.SEND) instanceof Reach.Behind<K, L> behind)) return null;
        var entry = trail.enter(behind.station());
        if (entry.step() == Trail.Step.LOOP) return TransferStatus.LOOP;
        if (entry.step() == Trail.Step.TOO_DEEP) return TransferStatus.TOO_DEEP;
        // A balancer already followed to its end without trouble leads to none from here either.
        if (clean.contains(behind.station())) return null;
        var balancer = behind.balancer();
        for (int row = 0; row < balancer.rows(); row++) {
            var next = balancer.destination(row);
            if (!next.set()) continue;
            var found = shape(network, behind.station(), next, entry.trail(), clean);
            if (found != null) return found;
        }
        clean.add(behind.station());
        return null;
    }

    /** What one row answers: through the balancer behind it, or from the application it reaches. */
    private static <K, L> Answer row(Run<K, L> run, K station, Endpoint destination, Trail<K> trail) {
        return switch (run.network().reach(station, destination, run.request())) {
            case Reach.Refused<K, L> refused -> Answer.refuse(refused.status());
            case Reach.Leaf<K, L> leaf -> run.leaf().apply(leaf.leaf());
            case Reach.Behind<K, L> behind -> {
                var entry = trail.enter(behind.station());
                if (entry.step() == Trail.Step.LOOP) yield Answer.refuse(TransferStatus.LOOP);
                if (entry.step() == Trail.Step.TOO_DEEP) yield Answer.refuse(TransferStatus.TOO_DEEP);
                // A balancer that could not serve this request answers the same when reached again by another row:
                // asking it once keeps balancers behind balancers from being asked over and over.
                var known = run.refused().get(behind.station());
                if (known != null) yield known;
                var answer = serve(run, behind.station(), behind.balancer(), entry.trail());
                // Behind the row nothing served: the row says what its rows said (all full, all unreachable...).
                if (!answer.done()) run.refused().put(behind.station(), answer);
                yield answer;
            }
        };
    }
}
