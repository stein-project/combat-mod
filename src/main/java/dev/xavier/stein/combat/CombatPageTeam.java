/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 *
 * Copyright (c) 2026 Breno Xavier
 */

package dev.xavier.stein.combat;

import dev.xavier.stein.loader.api.Keys;
import dev.xavier.stein.loader.api.Lang;
import dev.xavier.stein.loader.api.Option;
import dev.xavier.stein.loader.api.Page;

import java.util.function.BooleanSupplier;

/**
 * The team's part of Combat's page: my clan with the Fight View (Clan Protect, the hide key, what
 * it does to each group, the presence marker) and the allies. Built with {@link CombatPage}'s rows
 * (the feature switch with its key and "Show in list", the switch that saves).
 */
final class CombatPageTeam {

    private static final String INDENT = CombatPage.INDENT;
    private static final String SHOW_IN_LIST = CombatPage.SHOW_IN_LIST;

    private final SteinCombat mod;
    private final CombatPage rows;
    private final CombatConfig c;
    private final CombatKeys keys;

    /**
     * The detailed team form is on: every team option shows (the simple form shows only the key).
     */
    private final BooleanSupplier detailed;

    CombatPageTeam(SteinCombat mod, CombatPage rows) {
        this.mod = mod;
        this.rows = rows;
        this.c = mod.config;
        this.keys = mod.keys;
        this.detailed = () -> !mod.config.teamSimple;
    }

    /**
     * My clan and the allies, each in its own section: what is done to my clan (protection, the
     * hide key and how it hides them, their name as ghosts, the presence marker) and what is done
     * to the allies (allied clans, ghosts with the hide key, their name as ghosts, enemies by tag).
     */
    void fill(Page page) {
        myClan(page);
        allies(page);
    }

    /**
     * My clan and the Fight View: Clan Protect (what a hit on my clan does: lands, is blocked or
     * goes through to whoever is behind), then the Fight View ({@link #fightView}).
     */
    private void myClan(Page page) {
        page.section(tr("steincombat.section.myClan"));
        // Simple: the Fight View key and the marked lists only, with the team options fixed (see
        // CombatConfig#teamSimple). Detailed: every option, as chosen.
        page.option(
                Option.cycle(
                                tr("steincombat.teamMode"),
                                new String[] {
                                    tr("steincombat.teamMode.simple"),
                                    tr("steincombat.teamMode.detailed")
                                },
                                () -> c.teamSimple ? 0 : 1,
                                i -> {
                                    c.teamSimple = i == 0;
                                    mod.save();
                                })
                        .describe(tr("steincombat.teamMode.desc")));
        // Clan Protect: off, block or hit through, kept in its two switches (the key turns it on
        // and off; how it protects stays chosen).
        page.option(
                Option.cycle(
                                tr("steincombat.protect"),
                                new String[] {
                                    tr("steincombat.protect.off"),
                                    tr("steincombat.protect.block"),
                                    tr("steincombat.protect.through")
                                },
                                () -> !c.protectAllies ? 0 : c.clanHitThrough ? 2 : 1,
                                i -> {
                                    c.protectAllies = i != 0;
                                    if (i != 0) {
                                        c.clanHitThrough = i == 2;
                                    }
                                    mod.save();
                                })
                        .withKey(keys.clanProtect::key, keys.clanProtect::setKey)
                        .withCheck(
                                tr(SHOW_IN_LIST),
                                () -> rows.listed("clanProtect"),
                                v -> rows.setListed("clanProtect", v))
                        .visibleWhen(detailed));
        fightView(page);
        page.restore(
                () -> {
                    CombatConfig d = new CombatConfig();
                    c.teamSimple = d.teamSimple;
                    c.protectAllies = d.protectAllies;
                    c.clanHitThrough = d.clanHitThrough;
                    c.hideStyle = d.hideStyle;
                    c.clanInView = d.clanInView;
                    c.clanGhostName = d.clanGhostName;
                    c.presenceMarker = d.presenceMarker;
                    c.markerStyle = d.markerStyle;
                    c.markerColored = d.markerColored;
                    c.markerColorMode = d.markerColorMode;
                    c.markerColor = d.markerColor;
                    c.markerOpacity = d.markerOpacity;
                    c.ghostAllies = d.ghostAllies;
                    c.allyGhostName = d.allyGhostName;
                    c.ghostArmored = d.ghostArmored;
                    mod.save();
                    keys.clanProtect.setKey(Keys.KEY_NONE);
                    keys.hide.setKey(Keys.KEY_H);
                    keys.armoredGhosts.setKey(Keys.KEY_NONE);
                });
    }

    /**
     * The Fight View key and what it does to each group: my clan (visible, ghost or gone; a gone
     * clan's hits go through or follow Clan Protect; the ghosts' name; the presence marker), the
     * allies (ghosts or not; their name) and everyone else wearing all their armor (ghosts or not,
     * also on a key of its own).
     */
    private void fightView(Page page) {
        ClanGuard guard = mod.guard;
        page.option(
                rows.feature(
                        "steincombat.hide",
                        () -> guard.hiding,
                        v -> guard.hiding = v,
                        keys.hide,
                        "hiddenAllies"));
        // My clan in the Fight View: visible, a ghost, or gone (hideStyle keeps the two ways of
        // being gone).
        page.option(
                Option.cycle(
                                INDENT + tr("steincombat.view.clan"),
                                new String[] {
                                    tr("steincombat.view.visible"),
                                    tr("steincombat.view.ghost"),
                                    tr("steincombat.view.gone")
                                },
                                () -> c.clanInView ? 0 : c.hideStyle == ClanGuard.GHOST ? 1 : 2,
                                i -> {
                                    c.clanInView = i == 0;
                                    if (i == 1) {
                                        c.hideStyle = ClanGuard.GHOST;
                                    } else if (i == 2 && c.hideStyle == ClanGuard.GHOST) {
                                        c.hideStyle = ClanGuard.GONE;
                                    }
                                    mod.save();
                                })
                        .visibleWhen(detailed));
        BooleanSupplier clanGone =
                () -> detailed.getAsBoolean() && !c.clanInView && c.hideStyle != ClanGuard.GHOST;
        page.option(
                Option.cycle(
                                INDENT + INDENT + tr("steincombat.view.goneHit"),
                                new String[] {
                                    tr("steincombat.view.goneHit.through"),
                                    tr("steincombat.view.goneHit.protect")
                                },
                                () -> c.hideStyle == ClanGuard.DISAPPEAR ? 1 : 0,
                                i -> {
                                    c.hideStyle = i == 1 ? ClanGuard.DISAPPEAR : ClanGuard.GONE;
                                    mod.save();
                                })
                        .visibleWhen(clanGone));
        page.option(
                ghostName(
                                INDENT,
                                "steincombat.clanGhostName",
                                () -> c.clanGhostName,
                                i -> c.clanGhostName = i)
                        .visibleWhen(
                                () ->
                                        detailed.getAsBoolean()
                                                && !c.clanInView
                                                && c.hideStyle == ClanGuard.GHOST));
        marker(page, clanGone);
        // The allies in the Fight View: ghosts that still take every hit, or as they are.
        page.option(
                Option.cycle(
                                INDENT + tr("steincombat.view.allies"),
                                new String[] {
                                    tr("steincombat.view.visibles"), tr("steincombat.view.ghosts")
                                },
                                () -> c.ghostAllies ? 1 : 0,
                                i -> {
                                    c.ghostAllies = i == 1;
                                    mod.save();
                                })
                        .visibleWhen(detailed));
        page.option(
                ghostName(
                                INDENT,
                                "steincombat.allyGhostName",
                                () -> c.allyGhostName,
                                i -> c.allyGhostName = i)
                        .visibleWhen(() -> detailed.getAsBoolean() && c.ghostAllies));
        // Everyone else wearing all their armor (whoever Armor Gap does not mark): ghosts or not.
        page.option(
                Option.cycle(
                                INDENT + tr("steincombat.view.armored"),
                                new String[] {
                                    tr("steincombat.view.visibles"), tr("steincombat.view.ghosts")
                                },
                                () -> c.ghostArmored ? 1 : 0,
                                i -> {
                                    c.ghostArmored = i == 1;
                                    mod.save();
                                })
                        .visibleWhen(detailed));
        // The same, on a key of its own, without the Fight View (only how they look: ghosts still
        // take every hit).
        page.option(
                rows.feature(
                                "steincombat.armoredGhosts",
                                () -> guard.armoredKey,
                                v -> guard.armoredKey = v,
                                keys.armoredGhosts,
                                "armoredGhosts")
                        .describe(tr("steincombat.armoredGhosts.desc"))
                        .visibleWhen(detailed));
    }

    /**
     * The presence marker under my clan while it is gone: on or off, its style, its color (the
     * relation's, black or one picked) and its opacity.
     */
    private void marker(Page page, BooleanSupplier clanGone) {
        page.option(
                rows.toggle(
                                INDENT + INDENT + tr("steincombat.presenceMarker"),
                                () -> c.presenceMarker,
                                v -> c.presenceMarker = v)
                        .visibleWhen(clanGone));
        page.option(
                Option.cycle(
                                INDENT + INDENT + INDENT + tr("steincombat.markerStyle"),
                                new String[] {
                                    tr("steincombat.markerStyle.footprints"),
                                    tr("steincombat.markerStyle.square"),
                                    tr("steincombat.markerStyle.circle")
                                },
                                () -> c.markerStyle,
                                i -> {
                                    c.markerStyle = i;
                                    mod.save();
                                })
                        .visibleWhen(() -> clanGone.getAsBoolean() && c.presenceMarker));
        BooleanSupplier marker = () -> clanGone.getAsBoolean() && c.presenceMarker;
        page.option(
                Option.cycle(
                                INDENT + INDENT + INDENT + tr("steincombat.markerColor"),
                                new String[] {
                                    tr("steincombat.markerColor.relation"),
                                    tr("steincombat.markerColor.black"),
                                    tr("steincombat.markerColor.custom")
                                },
                                () -> c.markerColorMode,
                                i -> {
                                    c.markerColorMode = i;
                                    c.markerColored = i != CombatConfig.MARKER_BLACK;
                                    mod.save();
                                })
                        .visibleWhen(marker));
        page.option(
                Option.color(
                                INDENT
                                        + INDENT
                                        + INDENT
                                        + INDENT
                                        + tr("steincombat.markerColor.pick"),
                                () -> String.valueOf(c.markerColor),
                                v -> {
                                    c.markerColor = v.isEmpty() ? 'b' : v.charAt(0);
                                    mod.save();
                                })
                        .visibleWhen(
                                () ->
                                        marker.getAsBoolean()
                                                && c.markerColorMode
                                                        == CombatConfig.MARKER_CUSTOM));
        page.option(
                Option.slider(
                                INDENT + INDENT + INDENT + tr("steincombat.markerOpacity"),
                                10,
                                100,
                                5,
                                () -> c.markerOpacity,
                                v -> {
                                    c.markerOpacity = (int) Math.round(v);
                                    mod.save();
                                },
                                v -> Math.round(v) + "%")
                        .visibleWhen(marker));
    }

    /**
     * The allies (marked nicks and allied clans): never hidden nor protected (how they look in the
     * Fight View is in my clan's section) — and the enemies by tag.
     */
    private void allies(Page page) {
        page.section(tr("steincombat.section.allies"));
        page.option(
                rows.toggle(tr("steincombat.clanAllies"), () -> c.clanAllies, v -> c.clanAllies = v)
                        .visibleWhen(detailed));
        // Only needed when the clan's tag looks like a rank ("[PRO]"): typed here, it counts.
        page.option(
                new Option.Text(
                                tr("steincombat.myClanTag"),
                                "ABC",
                                () -> c.myClanTag,
                                v -> {
                                    String tag = Clans.tag(v);
                                    c.myClanTag = tag == null ? "" : tag;
                                    mod.save();
                                })
                        .describe(tr("steincombat.myClanTag.desc"))
                        .visibleWhen(detailed));
        // Off: only the marked nicks and clans are enemies, everyone else is neutral.
        page.option(
                rows.toggle(
                                tr("steincombat.everyoneEnemy"),
                                () -> c.everyoneEnemy,
                                v -> c.everyoneEnemy = v)
                        .visibleWhen(detailed));
        page.restore(
                () -> {
                    CombatConfig d = new CombatConfig();
                    c.clanAllies = d.clanAllies;
                    c.myClanTag = d.myClanTag;
                    c.everyoneEnemy = d.everyoneEnemy;
                    mod.save();
                });
    }

    /** What a group's ghosts show above their heads: the name, only the clan tag, or nothing. */
    private Option ghostName(
            String indent,
            String key,
            java.util.function.IntSupplier get,
            java.util.function.IntConsumer set) {
        return Option.cycle(
                indent + INDENT + tr(key),
                new String[] {
                    tr("steincombat.ghostName.shown"),
                    tr("steincombat.ghostName.clanTag"),
                    tr("steincombat.ghostName.hidden")
                },
                get,
                i -> {
                    set.accept(i);
                    mod.save();
                });
    }

    private static String tr(String key) {
        return Lang.tr(key);
    }
}
