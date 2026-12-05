package com.asagistudio.caac.client.screen;

import com.asagistudio.caac.network.address.Ipv4Subnet;
import org.junit.Test;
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
}
