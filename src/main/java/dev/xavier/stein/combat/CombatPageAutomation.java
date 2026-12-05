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
 * The automation part of Combat's page: Auto Armor (with its rules), Auto Refill, Smart Effect and
 * Auto Protect. Built with {@link CombatPage}'s rows (the feature switch with its key and "Show in
 * list", the switch that saves).
 */
final class CombatPageAutomation {

    private static final String INDENT = CombatPage.INDENT;

    private final SteinCombat mod;
    private final CombatPage rows;
    private final CombatConfig c;
    private final CombatKeys keys;

    CombatPageAutomation(SteinCombat mod, CombatPage rows) {
        this.mod = mod;
        this.rows = rows;
        this.c = mod.config;
        this.keys = mod.keys;
    }

    void fill(Page page) {
        autoArmor(page);
        autoRefill(page);
        smartEffect(page);
        autoProtect(page);
    }

    /** Auto Armor: on, the key, each piece's way and the swap threshold. */
    private void autoArmor(Page page) {
        page.section(tr("steincombat.autoArmor"));
        page.option(
                rows.feature(
                        "steincombat.autoArmor",
                        () -> c.autoArmor,
                        v -> {
                            c.autoArmor = v;
                            mod.save();
                        },
                        keys.autoArmor,
                        "autoArmor"));
        page.option(
                Option.cycle(
                        tr("steincombat.armor.config"),
                        new String[] {
                            tr("steincombat.armor.simple"), tr("steincombat.armor.perPiece")
                        },
                        () -> c.armorPerPiece ? 1 : 0,
                        i -> {
                            c.armorPerPiece = i == 1;
                            mod.save();
                        }));
        // Simple mode: one rule for the four pieces.
        armorRule(page, c.armorAll, "", () -> !c.armorPerPiece);
        // Per piece: the same rule, one for each piece, with its name in front.
        int[] pieces = {3, 2, 1, 0};
        for (int piece : pieces) {
            armorRule(
                    page,
                    c.armorRules[piece],
                    tr(AutoArmor.PIECE_KEYS[piece]) + ": ",
                    () -> c.armorPerPiece);
        }
        page.restore(
                () -> {
                    CombatConfig d = new CombatConfig();
                    c.autoArmor = d.autoArmor;
                    c.armorPerPiece = d.armorPerPiece;
                    c.armorAll.copyFrom(d.armorAll);
                    for (int i = 0; i < 4; i++) {
                        c.armorRules[i].copyFrom(d.armorRules[i]);
                    }
                    mod.save();
                    keys.autoArmor.setKey(Keys.KEY_NONE);
                });
    }

    /**
     * The options of one Auto Armor rule (mode, threshold, priority, durability, unenchanted,
     * keep).
     */
    private void armorRule(Page page, AutoArmor.Rule r, String prefix, BooleanSupplier when) {
        String[] modes = {
            tr("steincombat.armor.off"),
            tr("steincombat.armor.replace"),
            tr("steincombat.armor.swap")
        };
        page.option(
                Option.cycle(
                                prefix + tr("steincombat.armor.mode"),
                                modes,
                                () -> r.mode,
                                m -> {
                                    r.mode = m;
                                    mod.save();
                                })
                        .visibleWhen(when));
        // As Option (and not Option.Slider): visibleWhen is the base class's.
        Option threshold =
                Option.slider(
                        prefix + tr("steincombat.armor.threshold"),
                        5,
                        150,
                        5,
                        () -> r.threshold,
                        v -> {
                            r.threshold = (int) Math.round(v);
                            mod.save();
                        },
                        v -> String.valueOf(Math.round(v)));
        page.option(threshold.visibleWhen(when));
        page.option(
                Option.cycle(
                                prefix + tr("steincombat.armor.priority"),
                                new String[] {
                                    tr("steincombat.armor.highest"), tr("steincombat.armor.lowest")
                                },
                                () -> r.highest ? 0 : 1,
                                i -> {
                                    r.highest = i == 0;
                                    mod.save();
                                })
                        .visibleWhen(when));
        page.option(
                Option.cycle(
                                prefix + tr("steincombat.armor.durability"),
                                new String[] {
                                    tr("steincombat.armor.durability.off"),
                                    tr("steincombat.armor.durability.highest"),
                                    tr("steincombat.armor.durability.lowest")
                                },
                                () -> r.durability,
                                i -> {
                                    r.durability = i;
                                    mod.save();
                                })
                        .visibleWhen(when));
        page.option(
                rows.toggle(
                                prefix + tr("steincombat.armor.unenchanted"),
                                () -> r.unenchanted,
                                v -> r.unenchanted = v)
                        .visibleWhen(when));
        // Do not let it break: off, or Protection IV to X.
        String[] keep = {tr("steincombat.armor.off"), "IV", "V", "VI", "VII", "VIII", "IX", "X"};
        page.option(
                Option.cycle(
                                prefix + tr("steincombat.armor.keep"),
                                keep,
                                () -> r.keepLevel <= 0 ? 0 : r.keepLevel - 3,
                                i -> {
                                    r.keepLevel = i == 0 ? 0 : i + 3;
                                    mod.save();
                                })
                        .visibleWhen(when));
    }

    /** Auto Refill: works without Auto Armor; which pieces and armor fit are Auto Armor's rules. */
    private void autoRefill(Page page) {
        page.section(tr("steincombat.autoRefill"));
        page.option(
                rows.feature(
                        "steincombat.autoRefill",
                        () -> c.autoRefill,
                        v -> {
                            c.autoRefill = v;
                            mod.save();
                        },
                        keys.autoRefill,
                        "autoRefill"));
        page.option(
                Option.cycle(
                        tr("steincombat.refill.mode"),
                        new String[] {
                            tr("steincombat.refill.mode.empty"),
                            tr("steincombat.refill.mode.constant"),
                            tr("steincombat.refill.mode.key")
                        },
                        () -> c.refillMode,
                        i -> {
                            c.refillMode = i;
                            if (i == AutoRefill.ON_KEY) {
                                c.autoRefill = false; // on key it only turns on when asked
                            }
                            mod.save();
                        }));
        // "/bau vip" is the hint: the command of the server it was made for.
        page.option(
                new Option.Text(
                        tr("steincombat.refill.command"),
                        "/bau vip",
                        () -> c.refillCommand,
                        v -> {
                            if (!v.trim().isEmpty()) {
                                c.refillCommand = v;
                                mod.save();
                            }
                        }));
        Option target =
                Option.slider(
                        tr("steincombat.refill.target"),
                        1,
                        9,
                        1,
                        () -> c.refillTarget,
                        v -> {
                            c.refillTarget = (int) Math.round(v);
                            mod.save();
                        },
                        v -> String.valueOf(Math.round(v)));
        page.option(target.visibleWhen(() -> c.refillMode == AutoRefill.ON_KEY));
        page.option(
                rows.toggle(
                                tr("steincombat.refill.useWorn"),
                                () -> c.refillUseWorn,
                                v -> c.refillUseWorn = v)
                        .visibleWhen(() -> c.refillMode == AutoRefill.CONSTANT));
        page.option(
                rows.toggle(
                                tr("steincombat.refill.deposit"),
                                () -> c.refillDeposit,
                                v -> c.refillDeposit = v)
                        .visibleWhen(() -> c.refillMode != AutoRefill.CONSTANT));
        page.option(
                rows.toggle(
                        tr("steincombat.refill.window"),
                        () -> c.refillShowWindow,
                        v -> c.refillShowWindow = v));
        page.restore(
                () -> {
                    CombatConfig d = new CombatConfig();
                    c.autoRefill = d.autoRefill;
                    c.refillCommand = d.refillCommand;
                    c.refillShowWindow = d.refillShowWindow;
                    c.refillMode = d.refillMode;
                    c.refillTarget = d.refillTarget;
                    c.refillDeposit = d.refillDeposit;
                    c.refillUseWorn = d.refillUseWorn;
                    keys.autoRefill.setKey(Keys.KEY_NONE);
                    mod.save();
                });
    }

    /** Smart Effect: what to keep up and when. */
    private void smartEffect(Page page) {
        page.section(tr("steincombat.smartEffect"));
        page.option(
                rows.feature(
                        "steincombat.smartEffect",
                        () -> c.smartEffect,
                        v -> {
                            c.smartEffect = v;
                            mod.save();
                        },
                        keys.smartEffect,
                        "smartEffect"));
        page.option(
                rows.toggle(
                        tr("steincombat.effect.autoGapple"),
                        () -> c.autoGapple,
                        v -> c.autoGapple = v));
        page.option(
                rows.toggle(
                        tr("steincombat.effect.autoSpeed"),
                        () -> c.autoSpeed,
                        v -> c.autoSpeed = v));
        page.option(
                rows.toggle(
                        tr("steincombat.effect.autoStrength"),
                        () -> c.autoStrength,
                        v -> c.autoStrength = v));
        page.option(
                rows.toggle(
                        tr("steincombat.effect.waitEnemy"),
                        () -> c.effectWaitEnemy,
                        v -> c.effectWaitEnemy = v));
        Option radius =
                Option.slider(
                        INDENT + tr("steincombat.effect.radius"),
                        2,
                        32,
                        1,
                        () -> c.effectEnemyRadius,
                        v -> {
                            c.effectEnemyRadius = (int) Math.round(v);
                            mod.save();
                        },
                        v -> Math.round(v) + " " + tr("steincombat.effect.blocks"));
        page.option(radius.visibleWhen(() -> c.effectWaitEnemy));
        page.option(
                rows.toggle(
                        tr("steincombat.effect.onDamage"),
                        () -> c.effectOnDamage,
                        v -> c.effectOnDamage = v));
        page.restore(
                () -> {
                    CombatConfig d = new CombatConfig();
                    c.smartEffect = d.smartEffect;
                    c.autoGapple = d.autoGapple;
                    c.autoSpeed = d.autoSpeed;
                    c.autoStrength = d.autoStrength;
                    c.effectWaitEnemy = d.effectWaitEnemy;
                    c.effectEnemyRadius = d.effectEnemyRadius;
                    c.effectOnDamage = d.effectOnDamage;
                    mod.save();
                    keys.smartEffect.setKey(Keys.KEY_NONE);
                });
    }

    /**
     * Auto Protect: works without Smart Effect; in the order, after Regeneration and before Speed
     * and Strength.
     */
    private void autoProtect(Page page) {
        page.section(tr("steincombat.autoProtect"));
        page.option(
                rows.feature(
                        "steincombat.autoProtect",
                        () -> c.autoProtect,
                        v -> {
                            c.autoProtect = v;
                            mod.save();
                        },
                        keys.autoProtect,
                        "autoProtect"));
        page.option(
                rows.toggle(
                        tr("steincombat.protect.defend"),
                        () -> c.protectDefend,
                        v -> c.protectDefend = v));
        page.option(
                rows.toggle(
                        tr("steincombat.protect.survive"),
                        () -> c.protectSurvive,
                        v -> c.protectSurvive = v));
        // In whole hearts (the file keeps health points: 2 per heart).
        Option low =
                Option.slider(
                        INDENT + tr("steincombat.protect.low"),
                        1,
                        8,
                        1,
                        () -> c.protectLowHealth / 2.0,
                        v -> {
                            c.protectLowHealth = 2 * (int) Math.round(v);
                            c.fixProtectHealth(); // the exit goes up too, if it fell below
                            mod.save();
                        },
                        CombatPageAutomation::hearts);
        page.option(low.visibleWhen(() -> c.protectSurvive));
        Option resume =
                Option.slider(
                        INDENT + tr("steincombat.protect.resume"),
                        2,
                        10,
                        1,
                        () -> c.protectResumeHealth / 2.0,
                        v -> {
                            c.protectResumeHealth = 2 * (int) Math.round(v);
                            if (c.protectResumeHealth < c.protectLowHealth + 2) {
                                // The entry goes down too, if it ended up above.
                                c.protectLowHealth = c.protectResumeHealth - 2;
                            }
                            mod.save();
                        },
                        CombatPageAutomation::hearts);
        page.option(resume.visibleWhen(() -> c.protectSurvive));
        page.restore(
                () -> {
                    CombatConfig d = new CombatConfig();
                    c.autoProtect = d.autoProtect;
                    c.protectDefend = d.protectDefend;
                    c.protectSurvive = d.protectSurvive;
                    c.protectLowHealth = d.protectLowHealth;
                    c.protectResumeHealth = d.protectResumeHealth;
                    mod.save();
                    keys.autoProtect.setKey(Keys.KEY_NONE);
                });
    }

    /** The hearts of the slider: "1 heart", "3 hearts". */
    private static String hearts(double v) {
        long n = Math.round(v);
        return n == 1 ? tr("steincombat.protect.heart") : Lang.tr("steincombat.protect.hearts", n);
    }

    private static String tr(String key) {
        return Lang.tr(key);
    }
}
