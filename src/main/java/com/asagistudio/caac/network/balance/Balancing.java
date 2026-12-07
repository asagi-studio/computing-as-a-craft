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
 * again on the way closes a loop and is not entered.
 *
 * <p>The search behind the rows is a depth-first search for a way to an application that serves, in turn order. Within
 * one request a balancer that could not serve is entered again only when it is reached with more depth left than
 * before (a row cut off sixteen deep on a long way may serve on a short one), and an application that refused is not
 * asked again. So one request enters each balancer at most {@link Trail#MAX_DEPTH} times and asks each application
 * once, however the balancers point at one another: the number of ways through them, which grows without bound in a
 * mesh, does not count. A balancer that failed from one way may only seem to fail because a balancer on that way was
 * closed to it as a loop; then that one is still being asked, and whatever lies behind both is reached from it.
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

    /** A balancer that could not serve: what it said, and how much depth it had left (counting itself) when asked. */
    private record Failed(Answer answer, int left) {}

    /** One request on its way through the balancers: what is asked, and what could not serve it so far. */
    private record Run<K, L>(Network<K, L> network, Request request, boolean commit, Function<L, Answer> leaf,
                             Map<K, Failed> failed, Map<L, Answer> refusedBy) {}

    /**
     * Shares out one {@code request} from the balancer {@code balancer} at {@code station}: {@code leaf} tries an
     * application the request reached and answers whether it served; when it does not, it must change nothing. With
     * {@code commit} the request is carried out: the turn moves on and the row that served counts it. Without, it only
     * asks whether a row would serve, and {@code leaf} must change nothing either way.
     */
    public static <K, L> Answer serve(Network<K, L> network, K station, Balancer balancer, Request request, boolean commit,
                                      Function<L, Answer> leaf) {
        var run = new Run<>(network, request, commit, leaf, new HashMap<K, Failed>(), new HashMap<L, Answer>());
        return serve(run, station, balancer, Trail.start(station));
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

    /** What one row answers: through the balancer behind it, or from the application it reaches. */
    private static <K, L> Answer row(Run<K, L> run, K station, Endpoint destination, Trail<K> trail) {
        return switch (run.network().reach(station, destination, run.request())) {
            case Reach.Refused<K, L> refused -> Answer.refuse(refused.status());
            case Reach.Leaf<K, L> leaf -> {
                // An application that refused this request refuses it again: it is asked once.
                var known = run.refusedBy().get(leaf.leaf());
                if (known != null) yield known;
                var answer = run.leaf().apply(leaf.leaf());
                if (!answer.done()) run.refusedBy().put(leaf.leaf(), answer);
                yield answer;
            }
            case Reach.Behind<K, L> behind -> {
                var entry = trail.enter(behind.station());
                if (entry.step() == Trail.Step.LOOP) yield Answer.refuse(TransferStatus.LOOP);
                if (entry.step() == Trail.Step.TOO_DEEP) yield Answer.refuse(TransferStatus.TOO_DEEP);
                // A balancer that could not serve with as much depth left or more fails again: it is asked again only
                // when reached by a shorter way.
                int left = Trail.MAX_DEPTH - trail.depth();
                var failed = run.failed().get(behind.station());
                if (failed != null && failed.left() >= left) yield failed.answer();
                var answer = serve(run, behind.station(), behind.balancer(), entry.trail());
                // Behind the row nothing served: the row says what its rows said (all full, all unreachable...).
                if (!answer.done()) run.failed().put(behind.station(), new Failed(answer, left));
                yield answer;
            }
        };
    }

    /**
     * Whether every way behind a row of the balancer at {@code station} closes a loop (leads back to a balancer on the
     * way) or stands deeper than {@link Trail#MAX_DEPTH}: {@link TransferStatus#LOOP} or {@link TransferStatus#TOO_DEEP}
     * (the first found), or null when some way does neither. A row whose balancer has one row that loops and another
     * that reaches a storage is sound: items go by the storage, and the looping row is shown on that balancer's own
     * screen. Only the balancers are followed, so the screen can tell before any item moves; like {@link #serve}, each
     * balancer is followed again only when reached with more depth left.
     */
    public static <K, L> TransferStatus shape(Network<K, L> network, K station, Endpoint destination) {
        return shape(network, station, destination, Trail.start(station), new HashMap<>());
    }
    private record Shaped(TransferStatus status, int left) {}
    private static <K, L> TransferStatus shape(Network<K, L> network, K from, Endpoint destination, Trail<K> trail, Map<K, Shaped> seen) {
        if (!(network.reach(from, destination, Request.SEND) instanceof Reach.Behind<K, L> behind)) return null;
        var entry = trail.enter(behind.station());
        if (entry.step() == Trail.Step.LOOP) return TransferStatus.LOOP;
        if (entry.step() == Trail.Step.TOO_DEEP) return TransferStatus.TOO_DEEP;
        int left = Trail.MAX_DEPTH - trail.depth();
        var known = seen.get(behind.station());
        // A balancer found sound is sound from here too; one found unsound with as much depth left or more is again.
        if (known != null && (known.status() == null || known.left() >= left)) return known.status();
        var balancer = behind.balancer();
        TransferStatus first = null;
        for (int row = 0; row < balancer.rows(); row++) {
            var next = balancer.destination(row);
            if (!next.set()) continue;
            var found = shape(network, behind.station(), next, entry.trail(), seen);
            if (found == null) {
                first = null;
                break;
            }
            if (first == null) first = found;
        }
        seen.put(behind.station(), new Shaped(first, left));
        return first;
    }
}
