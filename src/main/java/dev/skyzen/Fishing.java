package dev.skyzen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.decoration.ArmorStand;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Fishing bite sound. When a fish bites, Hypixel shows "!!!" on an invisible armor stand over your bobber.
 * Skyzen spots that and plays a sound of your choice, louder (several copies at once if you like).
 * It can also mute Hypixel's own bite sound: it learns which sound that is from your first couple of bites.
 */
public final class Fishing {
	/** One note: which sound, its pitch, how many ticks after the start, and how loud next to the other notes. */
	record Note(Supplier<SoundEvent> event, float pitch, int delay, float gain) {
	}

	/** A sound you can pick: one or more notes (short soft tunes rather than one harsh blast). */
	public record Sound(String name, List<Note> notes) {
	}

	/** Note-block pitch for semitone n (0 to 24), as noteblocks tune: 12 is pitch 1.0. */
	static float semi(int n) {
		return (float) Math.pow(2, (n - 12) / 12.0);
	}

	private static Note n(Supplier<SoundEvent> e, float pitch, int delay, float gain) {
		return new Note(e, pitch, delay, gain);
	}

	public static final List<Sound> SOUNDS = List.of(
			new Sound("Soft chime", List.of(n(() -> SoundEvents.NOTE_BLOCK_CHIME.value(), semi(13), 0, 0.9f), n(() -> SoundEvents.NOTE_BLOCK_CHIME.value(), semi(20), 3, 0.75f))),
			new Sound("Bubble pop", List.of(n(() -> SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, 1.0f, 0, 1f), n(() -> SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, 1.3f, 2, 0.9f))),
			new Sound("Amethyst", List.of(n(() -> SoundEvents.AMETHYST_BLOCK_CHIME, 1.2f, 0, 1f), n(() -> SoundEvents.AMETHYST_BLOCK_CHIME, 1.6f, 3, 0.8f))),
			new Sound("Xylophone", List.of(n(() -> SoundEvents.NOTE_BLOCK_XYLOPHONE.value(), semi(12), 0, 0.8f), n(() -> SoundEvents.NOTE_BLOCK_XYLOPHONE.value(), semi(16), 2, 0.8f),
					n(() -> SoundEvents.NOTE_BLOCK_XYLOPHONE.value(), semi(19), 4, 0.8f))),
			new Sound("Harp", List.of(n(() -> SoundEvents.NOTE_BLOCK_HARP.value(), semi(19), 0, 0.9f), n(() -> SoundEvents.NOTE_BLOCK_HARP.value(), semi(24), 3, 0.8f))),
			new Sound("Flute", List.of(n(() -> SoundEvents.NOTE_BLOCK_FLUTE.value(), semi(17), 0, 0.9f), n(() -> SoundEvents.NOTE_BLOCK_FLUTE.value(), semi(21), 3, 0.9f))),
			new Sound("Bell", List.of(n(() -> SoundEvents.NOTE_BLOCK_BELL.value(), semi(18), 0, 0.8f))),
			new Sound("Splash", List.of(n(() -> SoundEvents.FISHING_BOBBER_SPLASH, 1.3f, 0, 1f))),
			new Sound("Retro", List.of(n(() -> SoundEvents.NOTE_BLOCK_BIT.value(), semi(14), 0, 0.6f), n(() -> SoundEvents.NOTE_BLOCK_BIT.value(), semi(21), 2, 0.6f))),
			new Sound("XP ding", List.of(n(() -> SoundEvents.EXPERIENCE_ORB_PICKUP, 1.0f, 0, 1f))),
			new Sound("Level up", List.of(n(() -> SoundEvents.PLAYER_LEVELUP, 1.4f, 0, 0.7f))),
			new Sound("Pling (loud)", List.of(n(() -> SoundEvents.NOTE_BLOCK_PLING.value(), semi(14), 0, 1f), n(() -> SoundEvents.NOTE_BLOCK_PLING.value(), semi(21), 2, 1f))),
			new Sound("Fanfare", List.of(n(() -> SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 0, 0.8f))));

	static int soundIndex(String name) {
		for (int i = 0; i < SOUNDS.size(); i++) if (SOUNDS.get(i).name().equals(name)) return i;
		return 0;
	}

	/** Notes waiting to play (the second and third notes of a tune). Only touched on the game thread. */
	private record Queued(long at, SoundEvent event, float pitch, float volume) {
	}

	private static final List<Queued> queued = new java.util.ArrayList<>();

	/** A sound the server played, kept for a moment so the bite sound can be learned. */
	private record Heard(String key, long at, boolean near) {
	}

	private static final ArrayDeque<Heard> recent = new ArrayDeque<>();
	private static final Map<String, Integer> votes = new HashMap<>();
	private static final Set<String> votedThisBite = new HashSet<>();
	private static boolean biteShowing;
	static volatile long lastBiteAt;
	/** Goes up by one on every bite; the second-screen alert page watches it. */
	static volatile long biteSeq;
	static volatile boolean fishingNow;
	/** Until when the big "REEL!" flash shows. */
	static long flashUntil;
	private static int bites;

	private Fishing() {
	}

	// ---------- spotting the bite (every tick) ----------

	static void tick(Minecraft mc) {
		playQueued(mc);
		var player = mc.player;
		fishingNow = player != null && player.fishing != null;
		if (fishingNow) Catches.lastFishingAt = System.currentTimeMillis();
		if (player == null || mc.level == null || player.fishing == null) {
			biteShowing = false;
			return;
		}
		boolean bite = false;
		for (ArmorStand stand : mc.level.getEntitiesOfClass(ArmorStand.class, player.fishing.getBoundingBox().inflate(4))) {
			Component name = stand.getCustomName();
			if (name != null && "!!!".equals(Stonks.clean(name.getString()))) {
				bite = true;
				break;
			}
		}
		if (bite && !biteShowing) onBite();
		biteShowing = bite;
	}

	private static void onBite() {
		long now = System.currentTimeMillis();
		lastBiteAt = now;
		biteSeq++;
		bites++;
		votedThisBite.clear();
		Config c = Config.get();
		if (c.biteSound) play(c.biteSoundType, c.biteLoudness, c.bitePitch);
		if (c.biteFlash) flashUntil = now + 1200;
		// sounds that came in just before the "!!!" (same or previous tick) count towards learning
		for (Heard h : recent) if (h.near() && now - h.at() <= 300) vote(h.key());
	}

	/** For the alert page (called on the link thread). */
	static String state() {
		return "{\"ok\":true,\"fishing\":" + fishingNow + ",\"seq\":" + biteSeq + ",\"lastBite\":" + lastBiteAt + ",\"now\":" + System.currentTimeMillis()
				+ ",\"evSeq\":" + Catches.seq + ",\"events\":" + Catches.eventsJson()
				+ ",\"stonksEnd\":" + Stonks.pageEnd + ",\"stonksBid\":" + Stonks.pageBid + "}";
	}

	// ---------- sounds from the server (called by the mixin) ----------

	/** Returns true if this sound should be muted. */
	public static boolean onLevelSound(double x, double y, double z, SoundEvent sound, float pitch) {
		if (SkyzenClient.off()) return false;
		Minecraft mc = Minecraft.getInstance();
		var player = mc.player;
		if (player == null || player.fishing == null || sound == null) return false;
		boolean near = player.fishing.distanceToSqr(x, y, z) < 36 || player.distanceToSqr(x, y, z) < 16;
		String key = key(sound, pitch);
		long now = System.currentTimeMillis();
		recent.addLast(new Heard(key, now, near));
		while (!recent.isEmpty() && (recent.size() > 40 || now - recent.peekFirst().at() > 2000)) recent.removeFirst();
		if (near && now - lastBiteAt <= 400) vote(key);   // sounds right after the "!!!"
		Config c = Config.get();
		return c.muteHypixelBite && near && !c.learnedBiteSound.isEmpty() && Arrays.asList(c.learnedBiteSound.split("\\|")).contains(key);
	}

	private static void vote(String key) {
		if (!votedThisBite.add(key)) return;
		votes.merge(key, 1, Integer::sum);
		if (bites < 2) return;
		// every sound heard at the bite in at least 2 bites (and in most of them) is the bite sound
		Set<String> learned = new LinkedHashSet<>();
		for (Map.Entry<String, Integer> e : votes.entrySet()) if (e.getValue() >= 2 && e.getValue() * 2 >= bites) learned.add(e.getKey());
		String joined = String.join("|", learned);
		Config c = Config.get();
		if (!learned.isEmpty() && !joined.equals(c.learnedBiteSound)) {
			c.learnedBiteSound = joined;
			Config.save();
		}
	}

	public static void forget() {
		votes.clear();
		votedThisBite.clear();
		bites = 0;
		Config.get().learnedBiteSound = "";
		Config.save();
	}

	public static String learnedText() {
		String s = Config.get().learnedBiteSound;
		if (s.isEmpty()) return "Learns it from your next 2 bites.";
		return "Learned: " + s.replace("minecraft:", "").replace("|", ", ");
	}

	// ---------- playing ----------

	/**
	 * Plays sound number type at loudness percent (5 to 300) with its pitch multiplied by pitch.
	 * Up to 100% is one sound at that volume. Minecraft won't play a single sound above 100%,
	 * so above that it plays 2 or 3 copies together, each at an even share (150% = 2 at 75%).
	 */
	public static void play(int type, int loudness, float pitch) {
		Minecraft mc = Minecraft.getInstance();
		Sound s = SOUNDS.get(Math.floorMod(type, SOUNDS.size()));
		float total = Math.max(5, Math.min(300, loudness)) / 100f;
		int copies = Math.max(1, Math.min(3, (int) Math.ceil(total - 0.001f)));
		float each = Math.min(1f, total / copies);
		long now = System.currentTimeMillis();
		for (Note note : s.notes()) {
			SoundEvent ev = note.event().get();
			float p = Math.max(0.5f, Math.min(2f, note.pitch() * pitch));
			float v = Math.max(0f, Math.min(1f, each * note.gain()));
			for (int i = 0; i < copies; i++) {
				if (note.delay() == 0) mc.getSoundManager().play(SimpleSoundInstance.forUI(ev, p, v));
				else queued.add(new Queued(now + note.delay() * 50L, ev, p, v));
			}
		}
	}

	private static void playQueued(Minecraft mc) {
		if (queued.isEmpty()) return;
		long now = System.currentTimeMillis();
		for (var it = queued.iterator(); it.hasNext(); ) {
			Queued q = it.next();
			if (q.at() > now) continue;
			mc.getSoundManager().play(SimpleSoundInstance.forUI(q.event(), q.pitch(), q.volume()));
			it.remove();
		}
	}

	public static void preview() {
		Config c = Config.get();
		play(c.biteSoundType, c.biteLoudness, c.bitePitch);
	}

	/** Short help under the loudness sliders. */
	static String loudnessHint(int loudness) {
		if (loudness <= 100) return "100% is normal. Your Minecraft volume applies.";
		return "Above 100% plays " + (loudness > 200 ? "3" : "2") + " copies together.";
	}

	/** One quiet sound (the loot wheel's tick), scaled by the alert loudness. */
	static void blip(SoundEvent ev, float pitch, float volume) {
		Minecraft mc = Minecraft.getInstance();
		float v = Math.max(0f, Math.min(1f, volume * Config.get().alertLoudness / 100f));
		if (v > 0) mc.getSoundManager().play(SimpleSoundInstance.forUI(ev, pitch, v));
	}

	/** Rare catches, the Stonks warning and big gambling wins use this loudness. */
	public static void playAlert(int type) {
		play(type, Config.get().alertLoudness, 1f);
	}

	private static String key(SoundEvent sound, float pitch) {
		return sound.location() + "@" + Math.round(pitch * 10) / 10.0;
	}

}
