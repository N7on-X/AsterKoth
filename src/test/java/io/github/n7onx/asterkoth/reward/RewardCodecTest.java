package io.github.n7onx.asterkoth.reward;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RewardCodecTest {

    private static void assertRoundTrip(String text) {
        assertEquals(text, RewardCodec.serialize(RewardCodec.parse(text)));
    }

    @Test
    void roundTrips() {
        assertRoundTrip("COMMAND:give %player% diamond 3");
        assertRoundTrip("ECONOMY:500.0");
        assertRoundTrip("25%|COMMAND:say 50%|half");
        assertRoundTrip("0.5%|ECONOMY:1000.0");
    }

    @Test
    void plainTextIsACommand() {
        assertEquals("COMMAND:say hi", RewardCodec.serialize(RewardCodec.parse("/say hi")));
    }

    @Test
    void rejectsMistakes() {
        assertNull(RewardCodec.parse("ECONOMY:lots"));
        assertNull(RewardCodec.parse("ECONOMY:-5"));
        assertNull(RewardCodec.parse("0%|ECONOMY:5"));
        assertNull(RewardCodec.parse("150%|ECONOMY:5"));
        assertNull(RewardCodec.parse(""));
    }

    @Test
    void chance() {
        RewardEntry always = new RewardEntry(new EconomyReward(1));
        assertTrue(always.wins(99.999));
        RewardEntry quarter = new RewardEntry(new EconomyReward(1), 25);
        assertTrue(quarter.wins(24.9));
        assertFalse(quarter.wins(25));
    }
}
