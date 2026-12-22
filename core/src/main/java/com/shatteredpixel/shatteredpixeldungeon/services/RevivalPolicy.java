package com.shatteredpixel.shatteredpixeldungeon.services;

/** Shared by the death path, save restoration and the final pre-play check. */
final class RevivalPolicy {
    private RevivalPolicy() {}

    static boolean eligible(int heroLevel, boolean used, boolean daily, boolean replay) {
        return heroLevel > 10 && !used && !daily && !replay;
    }
}
