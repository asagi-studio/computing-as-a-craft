package com.asagistudio.caac.network.balance;

import com.asagistudio.caac.network.service.Service;
import com.asagistudio.caac.network.transfer.TransferStatus;

/**
 * What a load balancer is asked to share out. Its rows need not all be the same kind of device: each request goes
 * round only the rows that can answer it, and passes the others over without counting them as a problem.
 */
public enum Request {
    /** An item sent to the balancer's address (by an importer, a transporter or a consumer): a row that takes items. */
    SEND(TransferStatus.NOT_RECEIVER),
    /** A transporter takes an item out of the balancer's address: a row that is a Simple Storage. */
    TAKE(TransferStatus.NOT_STORAGE),
    /** A consumer reads events from the balancer's address: a row that is a Simple CraftMQ. */
    READ(TransferStatus.NOT_QUEUE);

    private final TransferStatus wrongKind;
    Request(TransferStatus wrongKind) { this.wrongKind = wrongKind; }

    /** What a row that cannot answer this kind of request says: it is passed over. */
    public TransferStatus wrongKind() { return wrongKind; }

    /**
     * Whether the application {@code service} answers this request itself. A row reaching another load balancer is
     * asked again behind it; a device with no application (a generator's fuel) answers only {@link #SEND}.
     */
    public boolean answeredBy(Service service) {
        return switch (this) {
            case SEND -> service == Service.STORAGE || service == Service.CRAFTMQ || service == Service.EXPORTER
                    || service == Service.LIQUID_STORAGE || service == Service.LIQUID_EXPORTER;
            case TAKE -> service == Service.STORAGE || service == Service.LIQUID_STORAGE;
            case READ -> service == Service.CRAFTMQ;
        };
    }

    /** Whether {@code status} only says that a row is of another kind, not that something is wrong with it. */
    public static boolean wrongKind(TransferStatus status) {
        return status == TransferStatus.NOT_RECEIVER || status == TransferStatus.NOT_STORAGE || status == TransferStatus.NOT_QUEUE
                // A row that takes only the other kind of data (items or liquid) is passed over like a device of another kind.
                || status == TransferStatus.NO_ITEMS || status == TransferStatus.NO_LIQUIDS;
    }
}
