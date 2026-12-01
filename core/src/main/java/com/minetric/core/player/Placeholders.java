package com.minetric.core.player;

import com.minetric.api.Partner;
import com.minetric.api.PlayerState;
import com.minetric.core.partner.PartnerFeed;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * The values PlaceholderAPI shows as {@code %minetric_<name>%} (docs/placeholders.md), from the {@link PlayerCache}
 * and the partner feed only: never a call to Minetric. Platform-neutral, so the Bukkit expansion only forwards.
 * Unknown names answer null (PlaceholderAPI leaves the text as typed); a known one without a value answers "".
 */
public final class Placeholders {

    /** Every name, for the expansion's list and the docs */
    public static final List<String> NAMES = Collections.unmodifiableList(Arrays.asList(
        "creator", "creator_id", "creator_code", "joined_via", "joined_via_id", "address", "source",
        "qualified", "qualification", "has_gift", "gift", "gift_status", "creators"));

    private final PlayerCache cache;
    private final PartnerFeed feed;

    public Placeholders(PlayerCache cache, PartnerFeed feed) {
        this.cache = cache;
        this.feed = feed;
    }

    /**
     * A placeholder's value.
     *
     * @param player the player it is shown for, or null (the console, a hologram without a viewer)
     * @param yes    and {@code no}: PlaceholderAPI's own words for true and false
     */
    public String resolve(UUID player, String name, String yes, String no) {
        String key = name.toLowerCase(Locale.ROOT);
        if ("creators".equals(key)) return String.valueOf(feed.partners().size());
        if (!NAMES.contains(key)) return null;
        // What the player typed is known here; the rest is Minetric's
        if ("address".equals(key)) return orEmpty(player == null ? null : cache.address(player));
        if ("joined_via".equals(key)) return orEmpty(player == null ? null : feed.name(cache.joinedVia(player)));
        if ("joined_via_id".equals(key)) return orEmpty(player == null ? null : cache.joinedVia(player));
        // Asked for: from now on the cache reads players (it reads nothing while nobody shows its values)
        cache.activate();
        Optional<PlayerState> found = player == null ? Optional.empty() : cache.get(player);
        if (!found.isPresent()) {
            if (key.equals("qualified") || key.equals("has_gift")) return no;
            return "";
        }
        PlayerState state = found.get();
        switch (key) {
            case "creator": return orEmpty(feed.name(state.partner()));
            case "creator_id": return orEmpty(state.partner());
            case "creator_code": {
                Partner partner = feed.partner(state.partner());
                return partner == null ? "" : orEmpty(partner.code());
            }
            case "source": return orEmpty(state.sourceName() != null ? state.sourceName() : state.sourceKind());
            case "qualified": return "qualified".equals(state.qualification()) ? yes : no;
            case "qualification": return orEmpty(state.qualification());
            case "has_gift": return ready(state) ? yes : no;
            case "gift": return ready(state) ? orEmpty(state.giftReward()) : "";
            case "gift_status": return state.giftPartner() == null ? "none" : state.giftClaimed() ? "claimed" : "ready";
            default: return null;
        }
    }

    private static boolean ready(PlayerState state) {
        return state.giftPartner() != null && !state.giftClaimed();
    }

    private static String orEmpty(String text) {
        return text == null ? "" : text;
    }
}
