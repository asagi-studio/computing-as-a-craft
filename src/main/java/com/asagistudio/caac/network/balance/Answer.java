package com.asagistudio.caac.network.balance;

import com.asagistudio.caac.network.transfer.TransferStatus;
import java.util.List;

/**
 * What a row, or a whole load balancer, answered a request: done, or the status that says why not. {@code aboutRow}
 * tells whether the status describes the row itself (full, unreachable, another consumer reads it) rather than what
 * lies past it (the transporter's destination is full), so the balancer's screen marks only the row's own trouble.
 */
public record Answer(boolean done, TransferStatus status, boolean aboutRow) {
    public static final Answer DONE = new Answer(true, TransferStatus.SENDING, true);

    /** The row cannot serve, for a reason of its own. */
    public static Answer refuse(TransferStatus status) { return new Answer(false, status, true); }
    /** The row could serve, but what lies past it cannot. */
    public static Answer past(TransferStatus status) { return new Answer(false, status, false); }

    /**
     * What a balancer answers when no row served, from what its rows answered. A full row comes first ("all full or
     * unreachable"), then nothing to give (the rows are empty), then the first other trouble; rows only of another
     * kind say so last; with no row set there is no target.
     */
    public static Answer none(List<Answer> refusals) {
        Answer idle = null, first = null, kind = null;
        for (var refusal : refusals) {
            var status = refusal.status();
            if (status == TransferStatus.FULL) return refusal;
            if (status == TransferStatus.IDLE) { if (idle == null) idle = refusal; }
            else if (Request.wrongKind(status)) { if (kind == null) kind = refusal; }
            else if (first == null) first = refusal;
        }
        if (idle != null) return idle;
        if (first != null) return first;
        if (kind != null) return kind;
        return past(TransferStatus.NO_TARGET);
    }
}
