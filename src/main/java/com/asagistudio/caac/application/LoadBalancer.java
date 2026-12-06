package com.asagistudio.caac.application;

import com.asagistudio.caac.network.balance.Balancer;
import com.asagistudio.caac.network.balance.Request;
import com.asagistudio.caac.network.balance.RoundRobin;
import com.asagistudio.caac.network.transfer.Endpoint;
import com.asagistudio.caac.network.transfer.TransferSettings;
import com.asagistudio.caac.network.transfer.TransferStatus;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * A Simple Load Balancer on one PC port: {@link TransferSettings#BALANCER_ROWS} destinations ("address : port"),
 * which need not be the same kind of device. Its address stands for them all: each request made to it goes to the
 * next destination that can answer it ({@link com.asagistudio.caac.network.balance.Balancing}). It holds no items
 * and has no speed of its own: items pass at the pace of whoever sends or takes them. Its destinations and how many
 * items each passed stay in the PC when the card is taken out; breaking the PC drops nothing of it.
 */
public final class LoadBalancer implements Balancer {
    public static final int ROWS = TransferSettings.BALANCER_ROWS;
    private final Endpoint[] destinations = new Endpoint[ROWS];
    private final int[] sent = new int[ROWS];
    /** What each row did last, or null before it was asked: shown on the screen, not saved. */
    private final TransferStatus[] states = new TransferStatus[ROWS];
    /** Sending, taking and reading each keep their own turn, since each goes round only the rows that answer it. */
    private final Map<Request, RoundRobin> turns = new EnumMap<>(Request.class);
    private final Runnable changed;

    public LoadBalancer(Runnable changed) {
        this.changed = changed;
        Arrays.fill(destinations, Endpoint.NONE);
        for (var request : Request.values()) turns.put(request, new RoundRobin());
    }

    @Override public int rows() { return ROWS; }
    @Override public Endpoint destination(int row) { return destinations[row]; }
    @Override public RoundRobin turn(Request request) { return turns.get(request); }
    @Override public void served(int row) {
        if (sent[row] < Integer.MAX_VALUE) sent[row]++;
        states[row] = TransferStatus.SENDING;
        changed.run();
    }
    @Override public void observed(int row, TransferStatus status) { states[row] = status; }

    /** Points row {@code row} somewhere else (or nowhere): it starts counting again. */
    public void setDestination(int row, Endpoint destination) {
        if (destination.equals(destinations[row])) return;
        destinations[row] = destination;
        sent[row] = 0;
        states[row] = null;
        changed.run();
    }
    /** How many items row {@code row} has passed on since it was set. */
    public int sent(int row) { return sent[row]; }
    /** What row {@code row} did last; null when it has not been asked yet. */
    public TransferStatus state(int row) { return states[row]; }
    public boolean blank() { return Arrays.stream(destinations).noneMatch(Endpoint::set); }

    public void save(ValueOutput out) {
        for (int row = 0; row < ROWS; row++) destinations[row].save(out, "destination_" + row);
        out.putIntArray("sent", sent.clone());
    }
    public void load(ValueInput in) {
        for (int row = 0; row < ROWS; row++) destinations[row] = Endpoint.load(in, "destination_" + row);
        var saved = in.getIntArray("sent").orElse(new int[0]);
        Arrays.fill(sent, 0);
        System.arraycopy(saved, 0, sent, 0, Math.min(saved.length, ROWS));
        Arrays.fill(states, null);
    }
}
