package com.shatteredpixel.shatteredpixeldungeon.services;

import com.shatteredpixel.shatteredpixeldungeon.Challenges;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.items.Heap;
import com.shatteredpixel.shatteredpixeldungeon.items.Item;
import com.shatteredpixel.shatteredpixeldungeon.items.armor.ClothArmor;
import com.shatteredpixel.shatteredpixeldungeon.items.armor.glyphs.Thorns;
import com.shatteredpixel.shatteredpixeldungeon.items.artifacts.Artifact;
import com.shatteredpixel.shatteredpixeldungeon.items.keys.Key;
import com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfHealing;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.enchantments.Projecting;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.melee.Dagger;
import com.shatteredpixel.shatteredpixeldungeon.levels.Level;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.ui.Icons;
import com.shatteredpixel.shatteredpixeldungeon.utils.GLog;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndRewardedChoice;
import com.watabou.noosa.Game;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public final class RewardedAds {

    public enum Result { COMPLETED, CLOSED_EARLY, UNAVAILABLE }

    public enum StarterReward {
        WEAPON("starter_claim"), ARMOR("starter_armor_claim"), HEALING("starter_healing_claim");

        public final String messageKey;

        StarterReward(String messageKey) {
            this.messageKey = messageKey;
        }
    }

    public interface Callback {
        void finish(Result result);
    }

    public interface Provider {
        boolean available();
        void show(Callback callback);
    }

    private static Provider provider;

    private RewardedAds() {}

    public static void install(Provider service) {
        provider = service;
    }

    public static boolean available() {
        return provider != null && provider.available();
    }

    public static boolean availableForRun() {
        return !Dungeon.daily && !Dungeon.dailyReplay && available();
    }

    public static void show(Callback callback) {
        if (availableForRun()) {
            provider.show(callback);
        } else {
            callback.finish(Result.UNAVAILABLE);
        }
    }

    public static void checkStarterHealing(Hero hero) {
        if (hero.rewardedStarterArmorClaimed && !hero.rewardedStarterHealingUnlocked
                && hero.HP > 0 && hero.HP * 2 < hero.HT && !Dungeon.isChallenged(Challenges.NO_HEALING)) {
            hero.rewardedStarterHealingUnlocked = true;
        }
    }

    private static StarterReward nextStarterReward(Hero hero) {
        if (hero == null || hero.HP <= 0 || !hero.isAlive()) return null;
        if (!hero.rewardedStarterClaimed) return StarterReward.WEAPON;
        if (!hero.rewardedStarterArmorClaimed) return StarterReward.ARMOR;
        if (hero.rewardedStarterHealingUnlocked && !hero.rewardedStarterHealingClaimed
                && !Dungeon.isChallenged(Challenges.NO_HEALING)) return StarterReward.HEALING;
        return null;
    }

    public static StarterReward starterReward(Hero hero) {
        StarterReward reward = nextStarterReward(hero);
        if (reward == null || (reward != StarterReward.HEALING && (Dungeon.depth != 1 || Dungeon.branch != 0))
                || !availableForRun()) return null;
        return reward;
    }

    public static boolean grantStarter(Hero hero, StarterReward offer) {
        if (offer == null || !(Game.scene() instanceof GameScene) || Dungeon.hero != hero || Dungeon.level == null || starterReward(hero) != offer) {
            return false;
        }

        Item reward;
        switch (offer) {
            case WEAPON:
                reward = new Dagger().enchant(new Projecting());
                hero.rewardedStarterClaimed = true;
                break;
            case ARMOR:
                reward = new ClothArmor().inscribe(new Thorns());
                hero.rewardedStarterArmorClaimed = true;
                break;
            case HEALING:
                reward = new PotionOfHealing();
                hero.rewardedStarterHealingClaimed = true;
                break;
            default:
                throw new IllegalArgumentException("Unknown starter reward: " + offer);
        }
        reward.identify(false);
        if (!reward.collect(hero.belongings.backpack)) {
            Dungeon.level.drop(reward, hero.pos).sprite.drop();
        }
        GLog.p(Messages.get(WndRewardedChoice.class, "starter_received", reward.name()));
        saveProgress();
        return true;
    }

    public static void offerRevival(Hero hero) {
        if (Dungeon.hero != hero || !hero.rewardedRevivePending()) return;
        if (!availableForRun()) {
            hero.resolveRewardedDeath(false);
            return;
        }
        saveProgress();
        GameScene.show(new WndRewardedChoice(Icons.WARNING.get(), "revive",
                () -> hero.resolveRewardedDeath(true), () -> hero.resolveRewardedDeath(false)));
    }

    public static void offerChest(Hero hero, Heap heap, List<Item> loot) {
        if (loot.isEmpty()) return;
        Level level = Dungeon.level;
        Game.runOnRenderThread(() -> {
            if (Dungeon.hero != hero || !hero.isAlive() || !availableForRun() || Dungeon.level != level
                    || level.heaps.get(heap.pos) != heap || !(Game.scene() instanceof GameScene)) {
                return;
            }
            GameScene.show(new WndRewardedChoice(Icons.GOLD.get(), "chest", () -> {
                if (Dungeon.hero != hero || !hero.isAlive() || !availableForRun() || Dungeon.level != level
                        || level.heaps.get(heap.pos) != heap) return;
                List<Item> copies = new ArrayList<>();
                for (Item item : loot) {
                    if (heap.items.contains(item)) {
                        Item copy = item.duplicate();
                        if (copy != null) copies.add(copy);
                    }
                }
                for (Item copy : copies) heap.drop(copy);
                if (!copies.isEmpty()) {
                    GLog.p(Messages.get(WndRewardedChoice.class, "chest_received"));
                    saveProgress();
                }
            }, () -> {}));
        });
    }

    public static boolean eligibleChestItem(Item item) {
        return !item.unique && !(item instanceof Key) && !(item instanceof Artifact);
    }

    public static void saveProgress() {
        try {
            Dungeon.saveAll();
        } catch (IOException e) {
            Game.reportException(e);
        }
    }
}
