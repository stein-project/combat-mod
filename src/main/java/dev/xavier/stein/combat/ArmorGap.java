/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 *
 * Copyright (c) 2026 Breno Xavier
 */

package dev.xavier.stein.combat;

import dev.xavier.stein.loader.api.Entities;
import dev.xavier.stein.loader.api.Players;
import dev.xavier.stein.loader.api.Stacks;
import dev.xavier.stein.loader.api.helpers.Colors;
import dev.xavier.stein.loader.api.helpers.Relation;
import dev.xavier.stein.loader.api.helpers.Relations;
import dev.xavier.stein.loader.api.helpers.WorldRenderHelpers;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;

import java.util.Arrays;
import java.util.List;

/**
 * Armor Gap: players missing pieces of armor stand out, glowing in a color (their body and armor
 * tinted, pulsing, like the game's damage red) or outlined by their hit box, or both.
 *
 * <p>Only what the server shows: the worn pieces come from its equipment packets, the same ones
 * everyone's client draws. Left out: the marked allies and allied clans, your clan (the clan
 * plugin's team, or with "My clan is allied" on the clan tag in the name; a rank tag such as
 * "[VIP]" is not a clan, see {@link Clans}), invisible players and the server's NPCs ({@link
 * #isNpc}). With a Protection level chosen, a worn piece below it counts like a missing one: the
 * missing plus the weak pieces must reach the chosen number.
 *
 * <p>Everything is drawn as the game draws: the glow is the entity's own tint (it stays, mixed,
 * while the player is red from a hit) and the outline is depth-tested, so a block in front hides it
 * — nothing is seen through walls.
 *
 * <p>The list is rebuilt every few ticks; the per-frame questions (the tint is asked for every
 * living entity every frame) only look through it.
 */
final class ArmorGap {

    static final int GLOW = 0;
    static final int HITBOX = 1;
    static final int BOTH = 2;

    /** The Protection enchantment's id. */
    private static final int PROTECTION = 0;

    /** Ticks between rebuilds of the list: a piece put on or off shows within a quarter second. */
    private static final int EVERY = 5;

    /**
     * How strong the tint is, from the pulse's low to its high (alpha out of 255): strong enough to
     * read over skins and diamond armor at the pulse's lowest.
     */
    private static final int ALPHA_LOW = 110;

    private static final int ALPHA_HIGH = 190;

    /** The pulse's period. */
    private static final double PULSE_SECONDS = 1.2;

    /**
     * The UUID version NPC plugins give their player entities (players have 4 online and 3
     * offline).
     */
    private static final int NPC_UUID_VERSION = 2;

    /** {@code -Dsteincombat.log=true}: the counts in the log when they change. */
    private static final boolean LOG = Boolean.getBoolean("steincombat.log");

    private final SteinCombat mod;

    /** The players marked now: the first {@link #count}. */
    private Object[] marked = new Object[16];

    private int count;
    private int ticks;

    /**
     * The player entities left out as the server's NPCs ({@link #isNpc}): the first {@link
     * #npcCount}. "Fully armored as ghosts" leaves them alone too.
     */
    private Object[] npcs = new Object[8];

    private int npcCount;

    /** The glow's color, cached by its code (Colors.rgb takes a String). */
    private char rgbCode;

    private int rgb;
    private boolean rgbKnown;

    /** What the log said last ({@link #LOG}). */
    private int loggedMarked = -1;

    private int loggedNpcs = -1;

    ArmorGap(SteinCombat mod) {
        this.mod = mod;
    }

    /** Every tick: rebuilds the list now and then, or empties it when off or not allowed. */
    void tick(boolean allowed) {
        // "Fully armored as ghosts" (the Fight View's or its own key) needs the list too,
        // highlight or not.
        boolean view = mod.guard.armoredGhosts();
        if (!allowed || !(mod.config.armorGap || view)) {
            clear();
            return;
        }
        if (++ticks % EVERY == 0) {
            rebuild();
        }
    }

    private void clear() {
        Arrays.fill(marked, 0, count, null);
        count = 0;
        Arrays.fill(npcs, 0, npcCount, null);
        npcCount = 0;
    }

    private void rebuild() {
        clear();
        Object me = Entities.self();
        if (me == null) {
            return;
        }
        CombatConfig c = mod.config;
        List<Object> players = Entities.players();
        boolean tabTrusted = tabTrusted(players, me);
        for (int i = 0, n = players.size(); i < n; i++) {
            Object p = players.get(i);
            if (p == me || !Entities.isAlive(p)) {
                continue;
            }
            if (npcUuid(p) || tabTrusted && !listed(p)) {
                if (npcCount == npcs.length) {
                    npcs = Arrays.copyOf(npcs, npcCount * 2);
                }
                npcs[npcCount++] = p;
                continue;
            }
            if (Entities.isInvisible(p)
                    || Entities.distance(me, p) > c.armorGapRange
                    || friendly(Relations.of(p), p)
                    || !exposed(p, c)) {
                continue;
            }
            if (count == marked.length) {
                marked = Arrays.copyOf(marked, count * 2);
            }
            marked[count++] = p;
        }
        if (LOG && (count != loggedMarked || npcCount != loggedNpcs)) {
            loggedMarked = count;
            loggedNpcs = npcCount;
            mod.log()
                    .info(
                            "armor gap: "
                                    + count
                                    + " marked, "
                                    + npcCount
                                    + " NPCs (Tab trusted: "
                                    + tabTrusted
                                    + ")");
        }
    }

    /**
     * Does the Tab list tell players from NPCs here? Only when my own name is in it and most of the
     * player entities around (the NPC plugins' ones aside) are too. A server that hides the Tab or
     * fills it with rows of its own leaves me out; one that lists only my team, my faction or my
     * group leaves most of the others out. In both, being missing from the Tab says nothing, and
     * only the UUID tells an NPC ({@link #npcUuid}).
     */
    private static boolean tabTrusted(List<Object> players, Object me) {
        String self = Players.self();
        if (self == null || Players.ping(self) < 0) {
            return false;
        }
        int others = 0;
        int inTab = 0;
        for (int i = 0, n = players.size(); i < n; i++) {
            Object p = players.get(i);
            if (p == me || npcUuid(p)) {
                continue;
            }
            others++;
            if (listed(p)) {
                inTab++;
            }
        }
        return others == 0 || inTab * 2 > others;
    }

    /** In the Tab list: a row under this nick (looked up by nick, no copy of the list). */
    private static boolean listed(Object player) {
        String name = Entities.name(player);
        return name != null && Players.ping(name) >= 0;
    }

    /**
     * An NPC by its UUID: NPC plugins give their player entities version 2, which no account has.
     * It holds even while the plugin keeps the NPC's Tab row for a moment after spawning it.
     */
    private static boolean npcUuid(Object player) {
        return player instanceof Entity e
                && e.getUniqueID() != null
                && e.getUniqueID().version() == NPC_UUID_VERSION;
    }

    /**
     * Left out: me, the allies and my clan. My clan only when it is a real one: proven by the clan
     * plugin's team, or with "My clan is allied" on; a tag that merely matches mine (often a rank
     * the list does not know) is not enough.
     */
    private boolean friendly(Relation r, Object player) {
        if (r == Relation.SELF || r == Relation.ALLY) {
            return true;
        }
        if (r != Relation.GROUP || mod.config.clanAllies()) {
            return r == Relation.GROUP;
        }
        Clans.Clan clan = Clans.info(Entities.name(player));
        return clan.proven || clan.tag == null || !clan.tag.equals(Clans.mine());
    }

    /**
     * Missing at least the chosen number of pieces, counting as missing (when a Protection level is
     * chosen, {@link CombatConfig#armorGapWeakBelow}) each worn piece with Protection below it.
     */
    static boolean exposed(Object player, CombatConfig c) {
        if (!(player instanceof EntityLivingBase l)) {
            return false;
        }
        int gaps = 0;
        for (int slot = 1; slot <= 4; slot++) {
            Object s = l.getEquipmentInSlot(slot);
            if (s == null
                    || c.armorGapWeakBelow > 0
                            && Stacks.enchantLevel(s, PROTECTION) < c.armorGapWeakBelow) {
                gaps++;
            }
        }
        return gaps >= c.armorGapMissing;
    }

    /**
     * Left out as an NPC of the server: a player entity with an NPC plugin's UUID ({@link
     * #npcUuid}), or one missing from the Tab list where the Tab can be trusted ({@link
     * #tabTrusted}). Where it cannot, nobody is left out for the Tab alone.
     */
    boolean isNpc(Object entity) {
        for (int i = 0; i < npcCount; i++) {
            if (npcs[i] == entity) {
                return true;
            }
        }
        return false;
    }

    /** Is this player marked now? (Focus leaves only them solid.) */
    boolean isMarked(Object entity) {
        for (int i = 0; i < count; i++) {
            if (marked[i] == entity) {
                return true;
            }
        }
        return false;
    }

    /** The tint for this entity this frame (the EntityAppearance tint): pulsing, if marked. */
    int color(Object entity, int color) {
        if (count == 0
                || color != 0
                || !mod.config.armorGap
                || mod.config.armorGapStyle == HITBOX
                || !isMarked(entity)) {
            return color;
        }
        double phase = System.nanoTime() / 1e9 / PULSE_SECONDS * 2 * Math.PI;
        int alpha = ALPHA_LOW + (int) ((ALPHA_HIGH - ALPHA_LOW) * (0.5 + 0.5 * Math.sin(phase)));
        return alpha << 24 | rgb();
    }

    /**
     * The hit box outlines, in the world's drawing (WorldDraw), with the depth test like everything
     * the game draws: whatever stands in front hides them.
     */
    void frame() {
        if (count == 0 || !mod.config.armorGap || mod.config.armorGapStyle == GLOW) {
            return;
        }
        int argb = 0xFF000000 | rgb();
        for (int i = 0; i < count; i++) {
            WorldRenderHelpers.entityOutline(marked[i], 0.03, argb);
        }
    }

    private int rgb() {
        char code = mod.config.armorGapColor;
        if (!rgbKnown || code != rgbCode) {
            rgb = Colors.rgb(String.valueOf(code)) & 0xFFFFFF;
            rgbCode = code;
            rgbKnown = true;
        }
        return rgb;
    }
}
