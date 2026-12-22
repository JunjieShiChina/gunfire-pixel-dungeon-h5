package com.shatteredpixel.shatteredpixeldungeon.services;

public final class RevivalPolicyTest {
    public static void main(String[] args) {
        int cases = 0;
        for (int level = 1; level <= 40; level++) {
            for (int flags = 0; flags < 8; flags++) {
                boolean actual = RevivalPolicy.eligible(level, (flags & 1) != 0, (flags & 2) != 0, (flags & 4) != 0);
                if (actual != (level >= 11 && flags == 0)) {
                    throw new AssertionError("level=" + level + " flags=" + flags);
                }
                cases++;
            }
        }
        System.out.println("Revival eligibility passed: " + cases);
    }
}
