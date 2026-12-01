package com.minetric.core.command;

import com.minetric.api.Marker;
import com.minetric.api.Partner;
import com.minetric.api.PlayerState;
import com.minetric.api.Purchase;
import com.minetric.api.PurchaseStatus;
import com.minetric.core.MinetricCore;
import com.minetric.core.platform.CommandSource;
import com.minetric.core.platform.CommandSource.Tone;
import com.minetric.core.platform.OnlinePlayer;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * {@code /minetric} (alias {@code /mtr}): what a store, a menu, an NPC or a deploy script runs, and an admin's checks.
 * Every subcommand needs {@link #PERMISSION} (the console always has it). docs/commands.md explains each, with
 * examples for Tebex and other stores.
 */
public final class MinetricCommand {

    public static final String PERMISSION = "minetric.admin";
    public static final List<String> SUBCOMMANDS = Arrays.asList(
        "status", "test", "flush", "reload", "partners", "player", "claim", "purchase", "spend", "refund", "milestone", "survey", "marker", "help");

    private final MinetricCore core;

    public MinetricCommand(MinetricCore core) {
        this.core = core;
    }

    public void execute(CommandSource source, String[] args) {
        if (!source.isConsole() && !source.hasPermission(PERMISSION)) {
            source.reply(Tone.ERROR, "You need the " + PERMISSION + " permission.");
            return;
        }
        CommandLine line = CommandLine.parse(args);
        String sub = line.word(0) == null ? "help" : line.word(0).toLowerCase(Locale.ROOT);
        try {
            switch (sub) {
                case "status": status(source); break;
                case "test": core.test().whenComplete((text, error) -> source.reply(error == null ? Tone.SUCCESS : Tone.ERROR, error == null ? text : error.getMessage())); break;
                case "flush": flush(source); break;
                case "reload": reload(source); break;
                case "partners": partners(source); break;
                case "player": player(source, line); break;
                case "claim": claim(source, line); break;
                case "purchase": purchase(source, line, false); break;
                case "spend": purchase(source, line, true); break;
                case "refund": refund(source, line); break;
                case "milestone": milestone(source, line); break;
                case "survey": survey(source, line); break;
                case "marker": marker(source, line); break;
                default: help(source);
            }
        }
        catch (IllegalArgumentException | IllegalStateException error) {
            source.reply(Tone.ERROR, error.getMessage());
        }
    }

    /** Tab completion: subcommands, then online players' names where a player goes. */
    public List<String> complete(CommandSource source, String[] args) {
        List<String> out = new ArrayList<>();
        if (!source.isConsole() && !source.hasPermission(PERMISSION)) return out;
        if (args.length <= 1) {
            String start = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
            for (String sub : SUBCOMMANDS) if (sub.startsWith(start)) out.add(sub);
        }
        else if (args.length == 2 && Arrays.asList("player", "claim", "purchase", "spend", "refund", "milestone", "survey").contains(args[0].toLowerCase(Locale.ROOT))) {
            String start = args[1].toLowerCase(Locale.ROOT);
            for (OnlinePlayer player : core.host().players()) if (player.name().toLowerCase(Locale.ROOT).startsWith(start)) out.add(player.name());
        }
        return out;
    }

    private void help(CommandSource source) {
        source.reply(Tone.INFO, "Minetric " + core.version() + ": /minetric <subcommand>");
        source.reply(Tone.MUTED, "status, test, flush, reload, partners, player <player>");
        source.reply(Tone.MUTED, "claim <player>: claims their welcome gift, then runs gifts.commands");
        source.reply(Tone.MUTED, "purchase <player> <product> <price> <currency> [name=] [category=] [code=] [tx=] [line=] [tax=] [provider=]");
        source.reply(Tone.MUTED, "spend <player> <product> <amount> <currency> [name=] [category=] [code=] [tx=] [provider=]");
        source.reply(Tone.MUTED, "refund <player> <tx> [line=0] [status=refunded|chargeback|disputed|paid] [provider=]");
        source.reply(Tone.MUTED, "milestone <player> <key>   survey <player> <creator>");
        source.reply(Tone.MUTED, "marker <title> [kind=update|event|promotion|creator|marketing|outage|other] [starts=] [ends=] [note=] [id=]");
        source.reply(Tone.MUTED, "Any of them takes game=<server> for another of your Minetric servers.");
    }

    private void status(CommandSource source) {
        for (String text : core.statusLines()) source.reply(Tone.INFO, text);
    }

    private void flush(CommandSource source) {
        core.flushNow().whenComplete((report, error) -> {
            if (error != null) source.reply(Tone.ERROR, "Flush failed: " + error.getMessage());
            else if (report.failure != null && report.accepted == 0) source.reply(Tone.ERROR, "Not sent: " + report.failure + (report.spooled > 0 ? " (" + report.spooled + " kept on disk)" : ""));
            else source.reply(Tone.SUCCESS, "Sent: " + report.accepted + " taken, " + report.duplicates + " already known, " + report.rejected + " refused"
                + (report.spooled > 0 ? ", " + report.spooled + " kept on disk" : ""));
        });
    }

    private void reload(CommandSource source) {
        List<String> problems = core.reload();
        source.reply(Tone.SUCCESS, "Reloaded config.yml.");
        for (String problem : problems) source.reply(Tone.ERROR, problem);
    }

    private void partners(CommandSource source) {
        List<Partner> partners = core.partners();
        if (partners.isEmpty()) {
            source.reply(Tone.INFO, "No creators read yet (the feed is read every minute; /minetric test checks the key).");
            return;
        }
        source.reply(Tone.INFO, partners.size() + " creators:");
        for (Partner partner : partners) {
            source.reply(Tone.MUTED, partner.slug() + (partner.code() == null ? "" : " · code " + partner.code())
                + (partner.rewardName() == null ? "" : " · gift " + partner.rewardName())
                + (partner.hosts().isEmpty() ? "" : " · " + String.join(", ", partner.hosts())));
        }
    }

    /** What Minetric knows about a player, asked now (not the placeholders' cache): to check an attribution. */
    private void player(CommandSource source, CommandLine line) {
        if (line.words().size() < 2) throw new IllegalArgumentException("Usage: /minetric player <player>");
        Target target = target(line.word(1));
        core.player(target.id).whenComplete((found, error) -> {
            if (error != null) {
                source.reply(Tone.ERROR, "Minetric didn't answer: " + (error.getCause() == null ? error.getMessage() : error.getCause().getMessage()));
                return;
            }
            if (!found.isPresent()) {
                source.reply(Tone.INFO, "Minetric hasn't seen " + target.label() + " join yet (a first join takes a few seconds to arrive).");
                return;
            }
            PlayerState state = found.get();
            source.reply(Tone.INFO, target.label() + " · first join " + (state.firstSeenAt() == null ? "unknown" : state.firstSeenAt().toString().substring(0, 10)));
            source.reply(Tone.MUTED, "Came from: " + (state.sourceName() != null ? state.sourceName() : state.sourceKind() == null ? "unknown" : state.sourceKind())
                + (state.partner() == null ? "" : " (creator " + state.partner() + ")") + " · qualification: " + state.qualification());
            source.reply(Tone.MUTED, "Welcome gift: " + (state.giftPartner() == null ? "none" : (state.giftReward() == null ? "from " + state.giftPartner() : state.giftReward())
                + (state.giftClaimed() ? ", claimed" : ", waiting: /minetric claim " + target.label())));
            if (state.joinedVia() != null) source.reply(Tone.MUTED, "Joined this time through " + state.joinedVia() + "'s address.");
        });
    }

    /** claim <player>: their welcome gift, claimed on Minetric, then gifts.commands run. */
    private void claim(CommandSource source, CommandLine line) {
        if (line.words().size() < 2) throw new IllegalArgumentException("Usage: /minetric claim <player>");
        Target target = target(line.word(1));
        if (target.name == null) throw new IllegalArgumentException(target.label() + " isn't online here: a welcome gift is claimed for a player online");
        core.claimGift(target.id).whenComplete((result, error) -> {
            if (error != null) {
                source.reply(Tone.ERROR, "Not claimed: " + (error.getCause() == null ? error.getMessage() : error.getCause().getMessage()));
                return;
            }
            String gift = result.rewardName() == null ? "their welcome gift" : result.rewardName();
            switch (result.status()) {
                case CLAIMED:
                    source.reply(Tone.SUCCESS, "Claimed " + gift + " for " + target.label() + (result.creator() == null ? "" : " (from " + result.creator() + ")")
                        + (core.config().giftCommands.isEmpty() ? ". gifts.commands is empty: nothing ran." : ": gifts.commands ran."));
                    break;
                case ALREADY_CLAIMED: source.reply(Tone.INFO, target.label() + " already claimed their welcome gift: nothing ran."); break;
                case NO_GIFT: source.reply(Tone.INFO, target.label() + " has no welcome gift here (no creator brought them, or theirs offers none): nothing ran."); break;
                case UNKNOWN_PLAYER: source.reply(Tone.ERROR, "Minetric doesn't know " + target.label() + " yet (their first join is on its way): try again in a minute. Nothing ran."); break;
                default: source.reply(Tone.ERROR, "Not claimed, nothing ran. " + result.message().replaceAll("[.\\s]+$", "") + ". Try again later.");
            }
        });
    }

    /** purchase|spend <player> <product> <price> <currency> [options] */
    private void purchase(CommandSource source, CommandLine line, boolean premium) {
        String usage = premium ? "spend <player> <product> <amount> <currency>" : "purchase <player> <product> <price> <currency>";
        if (line.words().size() < 5) throw new IllegalArgumentException("Usage: /minetric " + usage);
        Target target = target(line.word(1));
        String currency = line.word(4);
        long amount;
        if (premium) {
            if (!Money.isPremiumCode(currency)) throw new IllegalArgumentException("\"" + currency + "\" isn't a premium currency code (letters, digits, _ and -)");
            if (!line.word(3).matches("\\d+")) throw new IllegalArgumentException("\"" + line.word(3) + "\" isn't a whole amount of " + currency);
            amount = Long.parseLong(line.word(3));
        }
        else {
            if (!Money.isCurrencyCode(currency)) throw new IllegalArgumentException("\"" + currency + "\" isn't an ISO currency code like EUR or USD");
            amount = Money.toMinor(line.word(3), currency);
        }
        String provider = option(line, "provider", premium ? "shop" : "store");
        String transaction = option(line, "tx", "cmd-" + UUID.randomUUID());
        Purchase.Builder builder = (premium ? Purchase.premium(provider, transaction) : Purchase.money(provider, transaction))
            .line(option(line, "line", "0"))
            .player(target.id, target.name)
            .product(line.word(2), line.option("name"), line.option("category"))
            .amount(amount, currency)
            .code(line.option("code"))
            .game(core.gameFor(line.option("game"), target.id));
        if (!premium && line.option("tax") != null) builder.tax(Money.toMinor(line.option("tax"), currency));
        Purchase purchase = builder.build();
        core.purchase(purchase);
        source.reply(Tone.SUCCESS, (premium ? "Spending" : "Sale") + " queued: " + target.label() + " bought " + purchase.productId() + " for " + line.word(3) + " " + purchase.currency()
            + (purchase.code() == null ? "" : " with code " + purchase.code()) + " (" + provider + " " + transaction + ")");
    }

    /** refund <player> <tx> [line=] [status=] [provider=] */
    private void refund(CommandSource source, CommandLine line) {
        if (line.words().size() < 3) throw new IllegalArgumentException("Usage: /minetric refund <player> <tx> [line=0] [status=refunded] [provider=store]");
        Target target = target(line.word(1));
        String wanted = option(line, "status", "refunded").toUpperCase(Locale.ROOT);
        PurchaseStatus.Status status;
        try {
            status = PurchaseStatus.Status.valueOf(wanted);
        }
        catch (IllegalArgumentException error) {
            throw new IllegalArgumentException("status is refunded, chargeback, disputed or paid");
        }
        core.purchaseStatus(new PurchaseStatus(option(line, "provider", "store"), line.word(2), option(line, "line", "0"), target.id, status, null,
            core.gameFor(line.option("game"), target.id)));
        source.reply(Tone.SUCCESS, "Status queued: " + line.word(2) + " " + status.wire());
    }

    private void milestone(CommandSource source, CommandLine line) {
        if (line.words().size() < 3) throw new IllegalArgumentException("Usage: /minetric milestone <player> <key>");
        Target target = target(line.word(1));
        core.milestone(core.gameFor(line.option("game"), target.id), target.id, line.word(2));
        source.reply(Tone.SUCCESS, "Milestone queued: " + target.label() + " reached " + line.word(2));
    }

    private void survey(CommandSource source, CommandLine line) {
        if (line.words().size() < 3) throw new IllegalArgumentException("Usage: /minetric survey <player> <creator>");
        Target target = target(line.word(1));
        core.survey(core.gameFor(line.option("game"), target.id), target.id, line.word(2).toLowerCase(Locale.ROOT));
        source.reply(Tone.SUCCESS, "Answer queued: " + target.label() + " came from " + line.word(2));
    }

    private void marker(CommandSource source, CommandLine line) {
        String title = line.rest(1).trim();
        if (title.isEmpty()) throw new IllegalArgumentException("Usage: /minetric marker <title> [kind=update] [starts=YYYY-MM-DD] [ends=YYYY-MM-DD] [note=] [id=]");
        if (title.length() > 80) throw new IllegalArgumentException("A marker's title is 80 characters at most");
        Marker.Kind kind = line.option("kind") == null ? Marker.Kind.UPDATE : Marker.Kind.parse(line.option("kind"));
        if (kind == null) throw new IllegalArgumentException("kind is update, event, promotion, creator, marketing, outage or other");
        Marker marker = Marker.of(kind, title).withId(line.option("id")).withNote(line.option("note"))
            .on(day(line.option("starts"), "starts"), day(line.option("ends"), "ends"));
        if (line.option("game") != null) marker = marker.forGame(line.option("game"));
        core.marker(marker).whenComplete((result, error) -> {
            if (error != null) source.reply(Tone.ERROR, "Marker not made: " + (error.getCause() == null ? error.getMessage() : error.getCause().getMessage()));
            else source.reply(Tone.SUCCESS, result.created() ? "Marker added: " + title : "That marker exists already (same id).");
        });
    }

    private static LocalDate day(String text, String what) {
        if (text == null) return null;
        try {
            return LocalDate.parse(text);
        }
        catch (DateTimeParseException error) {
            throw new IllegalArgumentException(what + " is a day like 2026-12-03");
        }
    }

    private static String option(CommandLine line, String key, String fallback) {
        String value = line.option(key);
        return value == null || value.trim().isEmpty() ? fallback : value.trim();
    }

    /** A player named by their id, or by their name when they are online here. */
    private Target target(String text) {
        if (text == null) throw new IllegalArgumentException("Name a player: their name (online) or their UUID");
        try {
            UUID id = UUID.fromString(text);
            OnlinePlayer online = core.host().player(id);
            return new Target(id, online == null ? null : online.name());
        }
        catch (IllegalArgumentException notAnId) {
            OnlinePlayer online = core.host().player(text);
            if (online == null) throw new IllegalArgumentException(text + " isn't online here: use their UUID ({id} or {uuid} in most stores)");
            return new Target(online.id(), online.name());
        }
    }

    private static final class Target {
        final UUID id;
        final String name;

        Target(UUID id, String name) {
            this.id = id;
            this.name = name;
        }

        String label() {
            return name == null ? id.toString() : name;
        }
    }
}
