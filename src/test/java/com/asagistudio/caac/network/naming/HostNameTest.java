package com.asagistudio.caac.network.naming;

import java.util.Optional;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class HostNameTest {
    private static Optional<HostName.Problem> problem(String typed) { return Optional.ofNullable(HostName.local(typed).problem()); }

    @Test
    public void takesLettersDigitsAndHyphens() {
        var name = HostName.local("kiln-1");
        assertTrue(name.ok());
        assertEquals("kiln-1.local", name.name().fqdn());
        assertEquals(HostName.LOCAL, name.name().domain());
    }

    @Test
    public void readsUpperCaseAsLowerCase() {
        assertEquals("kiln1.local", HostName.local("KiLn1").name().fqdn());
        assertEquals("kiln1.local", HostName.local("  KILN1 ").name().fqdn());
    }

    @Test
    public void allowsUpToFifteenCharactersWithoutTheSuffix() {
        assertTrue(HostName.local("a".repeat(15)).ok());
        assertEquals(Optional.of(HostName.Problem.TOO_LONG), problem("a".repeat(16)));
        assertTrue(HostName.local("a").ok());
    }

    @Test
    public void refusesWhatIsNoName() {
        assertEquals(Optional.of(HostName.Problem.EMPTY), problem(""));
        assertEquals(Optional.of(HostName.Problem.EMPTY), problem("   "));
        assertEquals(Optional.of(HostName.Problem.CHARACTERS), problem("kiln_1"));
        assertEquals(Optional.of(HostName.Problem.CHARACTERS), problem("kiln.1"));
        assertEquals(Optional.of(HostName.Problem.CHARACTERS), problem("かまど"));
        assertEquals(Optional.of(HostName.Problem.HYPHEN_EDGE), problem("-kiln"));
        assertEquals(Optional.of(HostName.Problem.HYPHEN_EDGE), problem("kiln-"));
        // Digits alone would read like an address.
        assertEquals(Optional.of(HostName.Problem.NO_LETTER), problem("1234"));
        assertFalse(HostName.local("12-34").ok());
    }

    @Test
    public void eachProblemHasAMessage() {
        for (var problem : HostName.Problem.values()) assertTrue(problem.key().startsWith("name.problem."));
        assertEquals("name.problem.too_long", HostName.Problem.TOO_LONG.key());
    }
}
