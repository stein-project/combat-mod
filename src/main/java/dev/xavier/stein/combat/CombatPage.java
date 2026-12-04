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
import dev.xavier.stein.loader.api.Panel;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Combat's page in the Panel, the only place to change it: options and the lists, all there. The
 * mod has no settings screen of its own (the Loader menu's "Configure" stays off for it). Option
 * labels, order, sections and the "Show in list" ids are what the player knows: they stay as they
 * are.
 */
final class CombatPage {

    /** "Show in list" next to each feature. */
    static final String SHOW_IN_LIST = "steincombat.showInList";

    /** Sub-options are indented under their option. */
    static final String INDENT = "  ";

    private final SteinCombat mod;
    private final CombatKeys keys;
    private final CombatConfig c;

    private CombatPage(SteinCombat mod) {
        this.mod = mod;
        this.keys = mod.keys;
        this.c = mod.config;
    }

    /** Builds the page; the Panel calls it every time it opens. */
    static void build(SteinCombat mod, Page page) {
        new CombatPage(mod).fill(page);
    }

    private void fill(Page page) {
        page.icon("combat");
        combat(page);
        ArmorGapPage.fill(mod, this, page);
        new CombatPageTeam(mod, this).fill(page);
        new CombatPageAutomation(mod, this).fill(page);
        new CombatPageItems(mod, this).fill(page);
        colors(page);
        // The list from the internet comes before the lists: it decides whether the ones below
        // apply.
        remote(page);
        lists(page);
    }

    /** A feature row: the switch, its key and "Show in list". */
    Option feature(
            String nameKey,
            BooleanSupplier get,
            java.util.function.Consumer<Boolean> set,
            Keys.Binding key,
            String listId) {
        return Option.toggle(tr(nameKey), get, set)
                .withKey(key::key, key::setKey)
                .withCheck(tr(SHOW_IN_LIST), () -> listed(listId), v -> setListed(listId, v));
    }

    /** Combat: the hit. */
    private void combat(Page page) {
        page.section(tr("steincombat.section.combat"));
        page.option(
                feature(
                        "steincombat.noHitDelay",
                        () -> c.noHitDelay,
                        v -> {
                            c.noHitDelay = v;
                            mod.save();
                        },
                        keys.noHitDelay,
                        "noHitDelay"));
        // Autoclick: last in line (it waits for armor, refill, effects and blocking), only with no
        // screen open.
        page.option(
                feature(
                        "steincombat.autoclick",
                        () -> c.autoclick,
                        v -> {
                            c.autoclick = v;
                            mod.save();
                        },
                        keys.autoclick,
                        "autoclick"));
        page.option(
                Option.cycle(
                        INDENT + tr("steincombat.autoclick.mode"),
                        new String[] {
                            tr("steincombat.autoclick.mode.hold"),
                            tr("steincombat.autoclick.mode.always")
                        },
                        () -> c.autoclickMode,
                        i -> {
                            c.autoclickMode = i;
                            mod.save();
                        }));
        // Shown with the autoclick off too: everything can be set before it is turned on by its
        // key.
        page.option(
                Option.slider(
                        INDENT + tr("steincombat.autoclick.cps"),
                        CombatConfig.AUTOCLICK_MIN,
                        CombatConfig.AUTOCLICK_MAX,
                        1,
                        () -> c.autoclickCps,
                        v -> {
                            c.autoclickCps = (int) Math.round(v);
                            mod.save();
                        },
                        v -> (int) Math.round(v) + " CPS"));
        // The W-tap after each hit needs Sprint's toggle sprint: say so when Sprint is missing.
        page.option(
                Option.action(INDENT + tr("steincombat.autoclick.wtapNeedsSprint"), "", () -> {})
                        .visibleWhen(() -> !SprintLink.available()));
        page.restore(
                () -> {
                    CombatConfig d = new CombatConfig();
                    c.noHitDelay = d.noHitDelay;
                    c.autoclick = d.autoclick;
                    c.autoclickMode = d.autoclickMode;
                    c.autoclickCps = d.autoclickCps;
                    mod.apply();
                    mod.save();
                    keys.noHitDelay.setKey(Keys.KEY_NONE);
                    keys.autoclick.setKey(Keys.KEY_NONE);
                });
    }

    /** The name colors by relation. */
    private void colors(Page page) {
        page.section(tr("steincombat.colorsSection"));
        page.option(
                toggle(tr("steincombat.colorNames"), () -> c.colorNames, v -> c.colorNames = v));
        page.option(
                Option.color(
                                tr("steincombat.clanColor"),
                                () -> String.valueOf(c.clanColor),
                                v -> {
                                    c.clanColor = v.charAt(0);
                                    mod.save();
                                })
                        .advanced());
        page.option(
                Option.color(
                                tr("steincombat.allyColor"),
                                () -> String.valueOf(c.allyColor),
                                v -> {
                                    c.allyColor = v.charAt(0);
                                    mod.save();
                                })
                        .advanced());
        page.option(
                Option.color(
                                tr("steincombat.enemyColor"),
                                () -> String.valueOf(c.enemyColor),
                                v -> {
                                    c.enemyColor = v.charAt(0);
                                    mod.save();
                                })
                        .advanced());
        page.option(
                Option.color(
                                tr("steincombat.neutralColor"),
                                () -> String.valueOf(c.neutralColor),
                                v -> {
                                    c.neutralColor = v.charAt(0);
                                    mod.save();
                                })
                        .advanced());
        page.restore(
                () -> {
                    CombatConfig d = new CombatConfig();
                    c.colorNames = d.colorNames;
                    c.clanColor = d.clanColor;
                    c.allyColor = d.allyColor;
                    c.enemyColor = d.enemyColor;
                    c.neutralColor = d.neutralColor;
                    mod.save();
                });
    }

    /** The list from the internet: URL mode, the address and "Refresh now". */
    private void remote(Page page) {
        RemoteList remote = mod.remote;
        page.section(tr("steincombat.remoteSection"));
        page.option(
                Option.toggle(
                        tr("steincombat.remoteOn"),
                        () -> c.remote,
                        v -> {
                            c.remote = v;
                            mod.save();
                            if (v) {
                                remote.fetch(false);
                            }
                            // The page changes shape (the lists become read-only, or get their
                            // fields back), and it is built when the Panel opens: without
                            // reopening,
                            // the player would turn the mode off and keep seeing the list without
                            // the fields, not understanding why they cannot write in it.
                            Panel.open(null, SteinCombat.NAME);
                        }));
        page.option(
                new Option.Text(
                        tr("steincombat.remoteUrl"),
                        tr("steincombat.remoteUrlHint"),
                        () -> c.remoteUrl,
                        v -> {
                            c.url(v);
                            remote.clearFailure();
                            mod.save();
                        }));
        page.option(
                Option.action(
                        tr("steincombat.remoteRefresh"), remote::status, () -> remote.fetch(true)));
        page.restore(
                () -> {
                    c.remote = false;
                    c.remoteUrl = "";
                    c.remoteFeeds.clear();
                    remote.clearFailure();
                    mod.save();
                });
    }

    /**
     * The allies and enemies lists: read-only in URL mode (the file rules them), editable
     * otherwise.
     */
    private void lists(Page page) {
        boolean url = c.remote;
        Marks marks = mod.marks;
        page.section(tr("steincombat.alliesShort"));
        if (url) {
            page.items(
                    () -> chips(mod.remote.feed().allyClans, mod.remote.feed().allies),
                    s -> {},
                    "",
                    false);
        } else {
            page.option(
                    new Option.Text(
                            tr("steincombat.addLabel"),
                            "",
                            () -> marks.pendingAlly,
                            v -> marks.pendingAlly = v));
            page.option(
                    Option.action(tr("steincombat.addPlayer"), "", () -> marks.addAlly(false))
                            .withKey(keys.ally::key, keys.ally::setKey));
            page.option(Option.action(tr("steincombat.addClan"), "", () -> marks.addAlly(true)));
            page.items(
                    () -> chips(c.allyClans, c.allies),
                    s -> {
                        String t = clanChip(s);
                        if (t != null) {
                            c.allyClans.remove(t);
                        } else {
                            c.removeAlly(s);
                        }
                        mod.save();
                    },
                    "",
                    true);
            // The default is no marked ally.
            page.restore(
                    () -> {
                        c.allies.clear();
                        c.allyClans.clear();
                        mod.save();
                        keys.ally.setKey(Keys.KEY_Y);
                    });
        }
        page.section(tr("steincombat.enemiesShort"));
        if (url) {
            page.items(
                    () -> chips(mod.remote.feed().enemyClans, mod.remote.feed().enemies),
                    s -> {},
                    "",
                    false);
        } else {
            page.option(
                    new Option.Text(
                            tr("steincombat.addLabel"),
                            "",
                            () -> marks.pendingEnemy,
                            v -> marks.pendingEnemy = v));
            page.option(
                    Option.action(tr("steincombat.addPlayer"), "", () -> marks.addEnemy(false))
                            .withKey(keys.enemy::key, keys.enemy::setKey));
            page.option(Option.action(tr("steincombat.addClan"), "", () -> marks.addEnemy(true)));
            page.items(
                    () -> chips(c.enemyClans, c.enemies),
                    s -> {
                        String t = clanChip(s);
                        if (t != null) {
                            c.enemyClans.remove(t);
                        } else {
                            c.removeEnemy(s);
                        }
                        mod.save();
                    },
                    "",
                    true);
            page.restore(
                    () -> {
                        c.enemies.clear();
                        c.enemyClans.clear();
                        mod.save();
                        keys.enemy.setKey(Keys.KEY_U);
                    });
        }
    }

    /** A plain switch that saves on change. */
    Option toggle(String label, BooleanSupplier get, java.util.function.Consumer<Boolean> set) {
        return Option.toggle(
                label,
                get,
                v -> {
                    set.accept(v);
                    mod.save();
                });
    }

    /**
     * Does the feature show in the HUD's active feature list ({@link ActiveFeatures})? It is the
     * checkbox on its row in the Panel (Option.withCheck).
     */
    boolean listed(String id) {
        return !c.featuresHidden.contains(id);
    }

    void setListed(String id, boolean shown) {
        c.featuresHidden.remove(id);
        if (!shown) {
            c.featuresHidden.add(id);
        }
        mod.save();
    }

    /**
     * A list for the Panel: the clans first, in brackets, then the nicks. The brackets are not
     * decoration — they tell the click whether it removed a clan or a player, and a three-letter
     * clan looks just like a three-letter nick.
     */
    private static List<String> chips(List<String> clans, List<String> nicks) {
        List<String> all = new ArrayList<>();
        for (String tag : clans) {
            all.add("[" + tag + "]");
        }
        all.addAll(nicks);
        return all;
    }

    /** The tag of a list item that is a clan ("[ABC]" -> "ABC"), or null if it is a nick. */
    private static String clanChip(String item) {
        return item.startsWith("[") ? Clans.tag(item) : null;
    }

    private static String tr(String key) {
        return Lang.tr(key);
    }
}
