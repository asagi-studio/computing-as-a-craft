package com.asagistudio.caac.network.balance;

import com.asagistudio.caac.network.transfer.Endpoint;
import com.asagistudio.caac.network.transfer.TransferStatus;

/** A load balancer's rows, as {@link Balancing} goes round them: what each names, whose turn it is, and what each did. */
public interface Balancer {
    int rows();

    /** Where row {@code row} points: an address or a name, and a port; unset rows are passed over. */
    Endpoint destination(int row);

    /** Whose turn it is for {@code request}: each kind of request keeps its own turn. */
    RoundRobin turn(Request request);

    /** Row {@code row} passed one item (or event) on. */
    void served(int row);

    /** What row {@code row} did last, for the balancer's screen. */
    void observed(int row, TransferStatus status);
}
