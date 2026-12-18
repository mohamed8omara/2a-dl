package com.a2.a2dl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The three list shapes the update path downloads. */
public class BlockListsTest {

    @Test
    public void readsAdblockPlusLines() {
        String body = "[Adblock Plus]\n"
                + "! Title: oisd big\n"
                + "||ads.example.com^\n"
                + "||tracker.example.net^$third-party\n"
                + "@@||good.example.org^\n"
                + "/banner/*/img^\n";
        BlockLists.Parsed parsed = BlockLists.parse(body);
        assertEquals(2, parsed.blocked.size());
        assertTrue(parsed.blocked.contains("ads.example.com"));
        assertTrue(parsed.blocked.contains("tracker.example.net"));
        assertEquals(1, parsed.kept.size());
        assertEquals("good.example.org", parsed.kept.get(0));
    }

    @Test
    public void readsPlainHostsPerLine() {
        String body = "#\n# Title: Phishing Army\n#\n"
                + "login-bank.example.com\n"
                + "  verify-account.example.net  \n"
                + "not a host\n";
        BlockLists.Parsed parsed = BlockLists.parse(body);
        assertEquals(2, parsed.blocked.size());
        assertTrue(parsed.blocked.contains("login-bank.example.com"));
        assertTrue(parsed.blocked.contains("verify-account.example.net"));
    }

    @Test
    public void readsHostsFileFormat() {
        String body = "# Title: StevenBlack/hosts\n"
                + "127.0.0.1 localhost\n"
                + "0.0.0.0 malware.example.com\n"
                + "0.0.0.0\tphish.example.org\n";
        BlockLists.Parsed parsed = BlockLists.parse(body);
        assertEquals(2, parsed.blocked.size());
        assertTrue(parsed.blocked.contains("malware.example.com"));
        assertTrue(parsed.blocked.contains("phish.example.org"));
    }

    @Test
    public void dropsRulesThatAreNotPlainHosts() {
        assertNull(BlockLists.hostOf("*/ads/*"));
        assertNull(BlockLists.hostOf("||example.com/path^"));
        assertNull(BlockLists.hostOf("localhost"));
        assertEquals("example.com", BlockLists.hostOf("||EXAMPLE.com^"));
        assertEquals("sub.example.com", BlockLists.hostOf("sub.example.com"));
    }

    @Test
    public void sameHostTwiceCountsOnce() {
        BlockLists.Parsed parsed = BlockLists.parse("a.example.com\na.example.com\n");
        assertEquals(1, parsed.blocked.size());
    }
}
