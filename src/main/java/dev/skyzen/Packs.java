package dev.skyzen;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Card packs: you get one for every new card, one for every daily job and a golden one for every finished set. Inside are
 * three of the cards you own, and each can come out in a finish: Shiny, Rainbow, Solid gold or Void. The best finish
 * you've pulled for a card is the one in your binder. The last card in a pack is always Shiny or better, a Rainbow or
 * better is never more than twenty packs away, and ten cards you didn't need make another pack.
 */
final class Packs {
	static final String[] FINISHES = {"", "Shiny", "Rainbow", "Solid gold", "Void"};
	static final int[] COLOURS = {0xFF9A94B0, 0xFFDDF2FF, 0xFFFF8AD8, 0xFFFFD34D, 0xFFB088FF};
	/** One card in how many. Golden packs: all Shiny or better, and the better ones three times as likely. */
	static final int[] ODDS = {0, 8, 30, 120, 600};
	static final int BOOST = 3, PITY = 20, SPARES = 10;
	private static final Random RNG = new Random();

	/** A card out of a pack, and the finish you had for it before. */
	record Pull(Trophies.Trophy card, int finish, int before) {
		boolean better() {
			return finish > before;
		}
	}

	private Packs() {
	}

	static int finish(String id) {
		return Config.get().finishes.getOrDefault(id, 0);
	}

	/** How many of your cards have at least this finish. */
	static int have(int finish) {
		int n = 0;
		for (int f : Config.get().finishes.values()) if (f >= finish) n++;
		return n;
	}

	/** How many of your cards have exactly this finish. */
	static int exactly(int finish) {
		int n = 0;
		for (int f : Config.get().finishes.values()) if (f == finish) n++;
		return n;
	}

	static int left() {
		return Config.get().packs + Config.get().goldPacks;
	}

	/** Pays out packs for cards and finished sets that haven't had theirs, ones from before there were packs too. */
	static void settle() {
		Config c = Config.get();
		int plain = 0, gold = 0;
		for (Trophies.Trophy t : Trophies.ALL) if (Trophies.has(t.id()) && c.packsFor.add(t.id())) plain++;
		for (int i = 0; i < Trophies.SETS.size(); i++) if (Trophies.countIn(i) == 9 && c.packsFor.add("set:" + i)) gold++;
		if (plain + gold == 0) return;
		c.packs += plain;
		c.goldPacks += gold;
		Config.save();
		if (gold > 0 || plain > 2) Trackers.chat(Component.literal("[SZ] You've got " + left() + " card pack" + (left() == 1 ? "" : "s") + " to open").withStyle(ChatFormatting.LIGHT_PURPLE)
				.append(Component.literal(gold > 0 ? " (a golden one for finishing a set!)" : "").withStyle(ChatFormatting.GOLD))
				.append(Component.literal(": /sz packs").withStyle(ChatFormatting.GRAY)));
	}

	/** The finish for a roll from 0 to 1. */
	static int roll(boolean golden, double r) {
		int boost = golden ? BOOST : 1;
		for (int f = 4; f >= 2; f--) {
			double p = boost / (double) ODDS[f];
			if (r < p) return f;
			r -= p;
		}
		return golden || r < 1.0 / ODDS[1] ? 1 : 0;
	}

	/** What's in a pack. Nothing is kept or counted until {@link #keep}. */
	static List<Pull> fill(boolean golden, boolean test) {
		List<Trophies.Trophy> pool = new ArrayList<>();
		for (Trophies.Trophy t : Trophies.ALL) if (Trophies.has(t.id())) pool.add(t);
		if (test && pool.size() < 3) for (Trophies.Trophy t : Trophies.ALL) if (t.tier() != Trophies.SECRET && !pool.contains(t)) pool.add(t);
		Collections.shuffle(pool, RNG);
		List<Pull> out = new ArrayList<>();
		int best = 0;
		for (int i = 0; i < 3 && !pool.isEmpty(); i++) {
			int f = roll(golden || test, RNG.nextDouble());
			if (i == 2) {
				f = Math.max(f, 1);
				if (!test && Math.max(best, f) < 2 && Config.get().packPity >= PITY - 1) f = 2;
			}
			best = Math.max(best, f);
			Trophies.Trophy t = pool.get(i % pool.size());
			int before = finish(t.id());
			for (Pull p : out) if (p.card() == t) before = Math.max(before, p.finish());   // only one or two cards to pick from
			out.add(new Pull(t, f, before));
		}
		return out;
	}

	/** The pack's open: its cards are yours. Returns true if the spares just made a new pack. */
	static boolean keep(List<Pull> pulls, boolean golden) {
		Config c = Config.get();
		if (golden) c.goldPacks = Math.max(0, c.goldPacks - 1);
		else c.packs = Math.max(0, c.packs - 1);
		c.packsOpened++;
		c.packPity++;
		boolean made = false;
		for (Pull p : pulls) {
			if (p.finish() >= 2) c.packPity = 0;
			if (p.better()) c.finishes.merge(p.card().id(), p.finish(), Math::max);
			else if (++c.spareCards >= SPARES) {
				c.spareCards -= SPARES;
				c.packs++;
				made = true;
			}
		}
		Config.save();
		return made;
	}

	static String summary() {
		int n = left();
		return (n == 0 ? "None to open" : n + " to open") + ". Three of your cards in each, some of them shiny.";
	}
}
