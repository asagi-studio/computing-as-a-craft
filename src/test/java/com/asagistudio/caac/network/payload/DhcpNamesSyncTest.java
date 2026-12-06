package com.asagistudio.caac.network.payload;

import static org.junit.Assert.assertEquals;

import com.asagistudio.caac.menu.DhcpMenu;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.address.Ipv4Subnet;
import com.asagistudio.caac.network.naming.HostName;
import com.asagistudio.caac.network.naming.NameTable;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.Test;

/** The names a DHCP server sends back to its screens arrive as sent, with the reason for a refused name. */
public class DhcpNamesSyncTest {
    private static DhcpNamesSync roundTrip(DhcpNamesSync sent) {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        DhcpNamesSync.write(buf, sent);
        return DhcpNamesSync.read(buf);
    }

    @Test
    public void namesAndRefusalArrive() {
        var subnet = Ipv4Subnet.parse("192.168.1.0/24").orElseThrow();
        var ip = Ipv4Address.parse("192.168.1.11").orElseThrow();
        var names = NameTable.EMPTY.assign(ip, HostName.local("kiln").name(), subnet).table();
        var refusal = new DhcpMenu.Refused(Ipv4Address.parse("192.168.1.12").orElseThrow(), "Kiln",
                new DhcpMenu.Refusal("name.taken", List.of("kiln.local", "192.168.1.11")));
        assertEquals(new DhcpNamesSync(7, names, Optional.of(refusal)), roundTrip(new DhcpNamesSync(7, names, Optional.of(refusal))));
        assertEquals(new DhcpNamesSync(3, NameTable.EMPTY, Optional.empty()), roundTrip(new DhcpNamesSync(3, NameTable.EMPTY, Optional.empty())));
    }
}
