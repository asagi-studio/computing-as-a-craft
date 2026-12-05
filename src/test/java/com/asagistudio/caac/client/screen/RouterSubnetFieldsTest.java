package com.asagistudio.caac.client.screen;

import com.asagistudio.caac.network.address.Ipv4Subnet;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public final class RouterSubnetFieldsTest {
    @Test
    public void roundTripsRouterFields() {
        assertTrue("new NIC defaults", RouterSubnetFields.fromSaved("").equals(new RouterSubnetFields("", "24")));
        for (int prefix = 0; prefix <= 30; prefix++) {
            var fields = new RouterSubnetFields("0.0.0.0", Integer.toString(prefix));
            assertTrue("independent fields round trip", RouterSubnetFields.fromSaved(fields.cidr()).equals(fields));
            assertTrue("valid prefix " + prefix, Ipv4Subnet.parse(fields.cidr()).isPresent());
        }
    }

    @Test
    public void previewsTheSubnetAndDeviceRange() {
        var lan = new RouterSubnetFields("192.168.0.1", "24").preview().orElseThrow();
        assertEquals("192.168.0.0/24", lan.subnet().toString());
        assertEquals("192.168.0.2 - .254", lan.hosts());
        assertEquals("192.168.0.255", lan.broadcast().toString());
        assertEquals("any address in the subnet gives the same preview", lan,
                new RouterSubnetFields("192.168.0.77", "24").preview().orElseThrow());
        assertEquals("a /30 has one device address", "192.168.1.254",
                new RouterSubnetFields("192.168.1.253", "30").preview().orElseThrow().hosts());
        assertEquals("wide subnets show whole addresses", "10.0.0.2 - 10.0.255.254",
                new RouterSubnetFields("10.0.0.1", "16").preview().orElseThrow().hosts());
        for (var incomplete : new RouterSubnetFields[]{new RouterSubnetFields("192.168.0", "24"),
                new RouterSubnetFields("192.168.0.1", ""), new RouterSubnetFields("192.168.0.1", "31")}) {
            assertTrue(incomplete.toString(), incomplete.preview().isEmpty());
        }
    }
}
