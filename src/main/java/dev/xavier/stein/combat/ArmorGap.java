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

import net.minecraft.entity.EntityLivingBase;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Armor Gap: players missing pieces of armor stand out, glowing in a color (their body and armor
 * tinted, pulsing, like the game's damage red) or outlined by their hit box, or both.
 *
 * <p>Only what the server shows: the worn pieces come from its equipment packets, the same ones
 * everyone's client draws. Left out: the marked allies and allied clans, your clan (the clan
 * plugin's team or the clan tag in the name; a rank tag such as "[VIP]" is not a clan, see {@link
 * Clans#RANKS}), invisible players and the server's NPCs (player entities that are not in the Tab
 * list; when the server hides the Tab from everyone, nobody is left out for it). With a Protection
 * level chosen, a worn piece below it counts like a missing one: the missing plus the weak pieces
 * must reach the chosen number.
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

    private final SteinCombat mod;

    /** The players marked now: the first {@link #count}. */
    private Object[] marked = new Object[16];

    private int count;
    private int ticks;

    /**
     * The player entities left out for not being in the Tab list (the server's NPCs): the first
     * {@link #npcCount}. "Fully armored as ghosts" leaves them alone too.
     */
    private Object[] npcs = new Object[8];

    private int npcCount;

    /** The Tab's nicks, refilled on each rebuild (not per frame). */
    private final Set<String> tab = new HashSet<>();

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
        boolean tabShown = tabShown(players, me);
        for (Object p : players) {
            if (p == me || !Entities.isAlive(p)) {
                continue;
            }
            if (tabShown && !tab.contains(Entities.name(p))) {
                if (npcCount == npcs.length) {
                    npcs = Arrays.copyOf(npcs, npcCount * 2);
                }
                npcs[npcCount++] = p;
                continue;
            }
            if (Entities.isInvisible(p)
                    || Entities.distance(me, p) > c.armorGapRange
                    || friendly(Relations.of(p))
                    || !exposed(p, c)) {
                continue;
            }
            if (count == marked.length) {
                marked = Arrays.copyOf(marked, count * 2);
            }
            marked[count++] = p;
        }
    }

    /**
     * Fills {@link #tab} and says whether the server shows the Tab list: at least one other player
     * entity around is in it. A server that hides the Tab from everyone (or shows only a fake one)
     * has nobody around in it, and then nobody is taken for an NPC.
     */
    private boolean tabShown(List<Object> players, Object me) {
        tab.clear();
        tab.addAll(Players.online());
        for (int i = 0, n = players.size(); i < n; i++) {
            Object p = players.get(i);
            if (p != me && tab.contains(Entities.name(p))) {
                return true;
            }
        }
        return false;
    }

    private static boolean friendly(Relation r) {
        return r == Relation.SELF || r == Relation.GROUP || r == Relation.ALLY;
    }

    /**
     * Missing at least the chosen number of pieces, counting as missing (when a Protection level is
     * chosen) each worn piece with Protection below that level.
     */
    static boolean exposed(Object player, CombatConfig c) {
        if (!(player instanceof EntityLivingBase l)) {
            return false;
        }
        int gaps = 0;
        for (int slot = 1; slot <= 4; slot++) {
            Object s = l.getEquipmentInSlot(slot);
            if (s == null
                    || c.armorGapProtection > 0
                            && Stacks.enchantLevel(s, PROTECTION) < c.armorGapProtection) {
                gaps++;
            }
        }
        return gaps >= c.armorGapMissing;
    }

    /** Left out for not being in the Tab list (an NPC of the server)? */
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
        return Colors.rgb(String.valueOf(mod.config.armorGapColor)) & 0xFFFFFF;
    }
}
