package com.asagistudio.caac.network.transfer;

import com.asagistudio.caac.network.transfer.SampleRule.Sample;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public final class SampleRuleTest {
    @Test
    public void anEmptyHandClears() {
        assertEquals(Sample.CLEAR, SampleRule.choose(true, false, false));
        assertEquals(Sample.CLEAR, SampleRule.choose(true, false, true));
    }

    @Test
    public void aContainerOfLiquidNamesTheLiquidAndWithShiftItself() {
        assertEquals(Sample.LIQUID, SampleRule.choose(false, true, false));
        assertEquals(Sample.ITEM, SampleRule.choose(false, true, true));
    }

    @Test
    public void anythingElseNamesItself() {
        assertEquals(Sample.ITEM, SampleRule.choose(false, false, false));
        assertEquals(Sample.ITEM, SampleRule.choose(false, false, true));
    }
}
