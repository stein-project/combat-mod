/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 *
 * Copyright (c) 2026 Breno Xavier
 */

package dev.xavier.stein.combat;

import dev.xavier.stein.loader.api.Players;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * A player's clan tag, read from the scoreboard: the {@code sc_ABC} team of this project's
 * SteinCombat server plugin or, on servers with another clan plugin, the team prefix ({@code "[ABC]
 * Nick"} in the Tab list; an option, on by default).
 *
 * <p>Brackets in a name are only a hint: servers put ranks there too. The rule, in order:
 *
 * <ol>
 *   <li>A clan of this project's plugin ({@code sc_} team) is proof and counts whatever its tag.
 *   <li>Every bracket group of the team prefix, then of the Tab name, is read ("[VIP] [ABC] Nick"
 *       has two). A tag the player typed — in the allied or enemy clans, or as their own clan's tag
 *       — counts as a clan wherever it is among them, even when it looks like a rank: it is the
 *       player's word about that tag (a real clan called "PRO" stays usable).
 *   <li>Otherwise the first tag that is not a usual rank ({@link #RANKS}: "[VIP]", "[MVP]",
 *       "[ADM]"...) is the clan, so two players with the same rank are not "the same clan" (Clan
 *       Protect, the Fight View, the name colors and Armor Gap all follow from here).
 * </ol>
 *
 * <p>On a server that uses the brackets for something else, the player can still turn the option
 * off.
 */
final class Clans {

    /** The SteinCombat plugin's teams on the scoreboard: "sc_" + tag. */
    private static final String CLAN_TEAM = "sc_";

    /**
     * Rank tags servers put in brackets before the nick, in upper case: never a clan unless the
     * clan plugin's team proves it or the player typed the tag in (see the class). Only
     * three-character ones matter (a clan tag has exactly three): donors, staff (admin, moderator,
     * manager, director, owner, helper, trial, builder, support), creators and testers.
     */
    static final Set<String> RANKS =
            Set.of(
                    "VIP", "MVP", "ADM", "MOD", "DEV", "OWN", "STF", "HLP", "AJD", "AUX", "SUP",
                    "YTB", "YTR", "BLD", "PRO", "GER", "DIR", "CEO", "TRL", "SRM", "JRM", "BTR",
                    "BET", "INF", "PAT");

    /** How long a looked-up clan stays cached. */
    private static final long CACHE_NANOS = 1_000_000_000L;

    /**
     * A player's clan and <b>where it came from</b>. The difference matters: the plugin's {@code
     * sc_TAG} team is proof (a clan plugin wrote it), while brackets in the name are only a hint —
     * on an ordinary server {@code [VIP]}, {@code [ADM]} and {@code [PRO]} have the same three
     * letters as a clan tag.
     */
    static final class Clan {
        static final Clan NONE = new Clan(null, false);

        final String tag;

        /**
         * It came from this project's clan plugin (an sc_TAG team), not from brackets in the name.
         */
        final boolean proven;

        Clan(String tag, boolean proven) {
            this.tag = tag;
            this.proven = proven;
        }
    }

    /** "No clan" is a valid answer and is cached too (hence containsKey, not computeIfAbsent). */
    private static final Map<String, Clan> CACHE = new HashMap<>();

    private static long cacheAt;

    private Clans() {}

    /**
     * The player's clan tag, cached for a second. The real lookup reads the scoreboard and the Tab
     * list, and finding a nick in the Tab list walks every player: the HUD's Tab list asks for each
     * player's relation and clan every frame, which became one walk per player per frame (with 200
     * on the list, tens of thousands of iterations per frame — that is what froze a held Tab).
     */
    static String of(String nick) {
        return info(nick).tag;
    }

    /** The same, with where it came from (see {@link Clan}). */
    static Clan info(String nick) {
        epoch();
        if (CACHE.containsKey(nick)) {
            return CACHE.get(nick);
        }
        Clan clan = lookup(nick);
        CACHE.put(nick, clan);
        return clan;
    }

    /**
     * Starts a new round of the clan cache if the current one is older than a second, and returns
     * when the current round started: the number changes with every new round, and that is how the
     * relation cache ({@link Teams}) knows the clans may have changed.
     */
    static long epoch() {
        long now = System.nanoTime();
        if (now - cacheAt > CACHE_NANOS) {
            CACHE.clear();
            cacheAt = now;
        }
        return cacheAt;
    }

    /** My clan's tag on this server, or null. */
    static String mine() {
        return Players.self() == null ? null : of(Players.self());
    }

    private static Clan lookup(String nick) {
        if (nick == null || Players.self() == null) {
            return Clan.NONE;
        }
        String team = Players.team(nick);
        SteinCombat mod = CombatApi.mod;
        boolean fromName = mod == null || mod.config.clanFromPrefix;
        if (team != null) {
            if (team.startsWith(CLAN_TEAM)) {
                // This project's clan plugin.
                return new Clan(tag(team.substring(CLAN_TEAM.length())), true);
            }
            if (fromName) {
                String prefix = clanTag(Players.prefix(nick));
                if (prefix != null) {
                    // Another plugin, through the team prefix.
                    return new Clan(prefix, false);
                }
            }
        }
        // The most common case: the server uses no team and puts the clan in the Tab name itself
        // ("[ABC] Nick"). Players.displayName is null when the server sends no name of its own.
        String named = fromName ? clanTag(Players.displayName(nick)) : null;
        return named == null ? Clan.NONE : new Clan(named, false);
    }

    /**
     * The clan in a name or prefix, by the rule of the class: a typed tag among its bracket groups,
     * otherwise the first one that is not a rank, otherwise null (and the lookup goes on: a server
     * with the rank in the team prefix may still have the clan in the Tab name).
     */
    private static String clanTag(String text) {
        SteinCombat mod = CombatApi.mod;
        return clanTag(text, mod == null ? null : mod.teams::declaresClan);
    }

    /**
     * {@link #clanTag(String)} with the typed tags given (null: none), for the self-test too.
     *
     * @param text a team prefix or Tab name, with colors
     * @param typed whether the player typed this tag in (allied or enemy clans, or their own)
     */
    static String clanTag(String text, java.util.function.Predicate<String> typed) {
        if (text == null || text.indexOf('[') < 0) {
            return null;
        }
        String clean = text.replaceAll("§.", "");
        String first = null;
        int from = 0;
        while (true) {
            int open = clean.indexOf('[', from);
            int close = open < 0 ? -1 : clean.indexOf(']', open + 1);
            if (close < 0) {
                return first;
            }
            from = close + 1;
            open = clean.lastIndexOf('[', close); // "[a[ABC]": the innermost group
            String tag = tag(clean.substring(open, close + 1));
            if (tag == null) {
                continue;
            }
            if (typed != null && typed.test(tag)) {
                return tag;
            }
            if (first == null && !RANKS.contains(tag)) {
                first = tag;
            }
        }
    }

    /**
     * A typed clan tag ("abc" or "[ABC]") in upper case, or null if it is not a tag.
     *
     * <p><b>Exactly three</b> letters or digits: it is the server's format, and it is what tells a
     * clan apart from anything else in brackets in a name ("[ADMIN]" or "[PV]" are not clans). A
     * tag typed by the player (the clan lists) counts as typed; a rank tag read from a name is left
     * out by the lookup ({@link #RANKS}).
     */
    static String tag(String raw) {
        if (raw == null) {
            return null;
        }
        String t = raw.trim();
        if (t.startsWith("[") && t.endsWith("]") && t.length() >= 2) {
            t = t.substring(1, t.length() - 1).trim();
        }
        return t.matches("[A-Za-z0-9]{3}") ? t.toUpperCase(Locale.ROOT) : null;
    }

    /** A Minecraft nick: 1 to 16 letters, digits or underscores. */
    static boolean validNick(String nick) {
        return nick != null && nick.matches("[A-Za-z0-9_]{1,16}");
    }
}
