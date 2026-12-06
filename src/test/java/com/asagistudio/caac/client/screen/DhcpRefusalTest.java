package com.asagistudio.caac.client.screen;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.asagistudio.caac.menu.DhcpMenu;
import com.asagistudio.caac.network.address.Ipv4Address;
import java.util.List;
import org.junit.Test;

/** A refused name is shown only under the row it was sent for, while the field still holds that name. */
public class DhcpRefusalTest {
    private static Ipv4Address ip(String text) { return Ipv4Address.parse(text).orElseThrow(); }
    private static final DhcpMenu.Refused KILN_ON_A = new DhcpMenu.Refused(ip("192.168.1.12"), "Kiln",
            new DhcpMenu.Refusal("name.taken", List.of("kiln.local", "192.168.1.11")));

    @Test
    public void shownWhileTheRequestIsStillOnScreen() {
        assertTrue(DhcpScreen.answers(KILN_ON_A, ip("192.168.1.12"), "Kiln"));
        assertTrue("The field shows the name as kept, in lower case", DhcpScreen.answers(KILN_ON_A, ip("192.168.1.12"), "kiln"));
    }

    @Test
    public void notShownOnceThePlayerMovedOn() {
        assertFalse("Another row is selected", DhcpScreen.answers(KILN_ON_A, ip("192.168.1.13"), "Kiln"));
        assertFalse("Nothing is selected", DhcpScreen.answers(KILN_ON_A, null, "Kiln"));
        assertFalse("The name was changed since", DhcpScreen.answers(KILN_ON_A, ip("192.168.1.12"), "kiln2"));
    }
}
