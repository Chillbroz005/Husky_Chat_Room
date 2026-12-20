package com.chillbroz.huskychat;

final class ChatNavigation {
    enum Action { IGNORE, ROOMS, PROMPT, MINIMIZE }
    private long previous = -1;

    Action back(boolean inChat, long elapsedMs) {
        long gap = elapsedMs - previous;
        if (previous >= 0 && gap < 200) return Action.IGNORE;
        boolean confirmed = previous >= 0 && gap <= 2000;
        previous = elapsedMs;
        if (inChat) return Action.ROOMS;
        if (!confirmed) return Action.PROMPT;
        reset();
        return Action.MINIMIZE;
    }

    void reset() { previous = -1; }
}
