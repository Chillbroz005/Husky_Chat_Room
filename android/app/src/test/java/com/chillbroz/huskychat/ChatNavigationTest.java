package com.chillbroz.huskychat;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static com.chillbroz.huskychat.ChatNavigation.Action.*;

public class ChatNavigationTest {
    @Test public void chatBackReturnsOnceAndIgnoresDuplicate() {
        ChatNavigation nav = new ChatNavigation();
        assertEquals(ROOMS, nav.back(true, 1000));
        assertEquals(IGNORE, nav.back(false, 1040));
        assertEquals(MINIMIZE, nav.back(false, 1600));
    }

    @Test public void exitRequiresRecentDeliberatePress() {
        ChatNavigation nav = new ChatNavigation();
        assertEquals(PROMPT, nav.back(false, 100));
        assertEquals(IGNORE, nav.back(false, 180));
        assertEquals(PROMPT, nav.back(false, 2200));
        nav.reset();
        assertEquals(PROMPT, nav.back(false, 2600));
        assertEquals(MINIMIZE, nav.back(false, 3000));
    }
}
