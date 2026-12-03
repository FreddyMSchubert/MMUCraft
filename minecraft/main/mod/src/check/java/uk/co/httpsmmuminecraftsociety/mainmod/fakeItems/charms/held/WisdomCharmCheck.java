package uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.held;

import com.google.gson.JsonParseException;

import java.util.List;

public final class WisdomCharmCheck {
    private WisdomCharmCheck() {}

    public static void main(String[] args) {
        var quotes = WisdomCharm.parseZenQuotes("""
                [{"q":"Keep going.","a":"A Person","h":"<blockquote>Ignore this</blockquote>"},
                 {"q":"","a":"Nobody"}]
                """);
        assert quotes.size() == 1;
        assert quotes.getFirst().equals("Keep going.");
        assert WisdomCharm.splitPages("First|Second|Third").equals(List.of("First", "Second", "Third"));
        assert WisdomCharm.splitPages("First||Third").equals(List.of("First", "", "Third"));
        assert WisdomCharm.splitPages("One page\n\nNew paragraph").equals(List.of("One page\n\nNew paragraph"));

        try {
            WisdomCharm.parseZenQuotes("[{\"q\":\"Too many requests\"}]");
            throw new AssertionError("Invalid API response was accepted");
        } catch (JsonParseException expected) {
            // The free API may return an error object instead of quote data.
        }
    }
}
