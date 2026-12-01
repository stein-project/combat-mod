/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 *
 * Copyright (c) 2026 Breno Xavier
 */

package dev.xavier.stein.combat;

import dev.xavier.stein.loader.api.Option;

import java.util.function.Supplier;

/**
 * A Panel row with live text: the label on the left, whatever {@code value} says at the moment on
 * the right, and the click runs {@code run}. It is "Refresh now", which must show the fetch's
 * status while it runs — {@link Option#action} keeps a fixed text, chosen when the page was built.
 *
 * <p>The Loader API has no live-text button (and {@link Option} cannot be subclassed any more): a
 * one-value {@link Option#cycle} whose only name is refreshed each time the Panel reads it.
 */
final class LiveLine {

    private LiveLine() {}

    static Option of(String label, Supplier<String> value, Runnable run) {
        String[] names = {""};
        return Option.cycle(
                label,
                names,
                () -> {
                    names[0] = value.get();
                    return 0;
                },
                i -> run.run());
    }
}
