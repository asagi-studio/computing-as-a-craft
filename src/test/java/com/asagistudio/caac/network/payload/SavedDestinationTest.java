package com.asagistudio.caac.network.payload;

import static org.junit.Assert.assertEquals;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.Test;

/** What the server saved for a destination field arrives as sent. */
public class SavedDestinationTest {
    @Test
    public void arrivesAsSent() {
        var sent = new SavedDestination(5, "route2", "kiln1.local", 0);
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        SavedDestination.write(buf, sent);
        assertEquals(sent, SavedDestination.read(buf));
    }
}
