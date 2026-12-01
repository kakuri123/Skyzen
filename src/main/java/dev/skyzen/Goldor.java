package dev.skyzen;

import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Floor 7 / Master 7 boss help, Storm to the Core:
 * <ul>
 * <li>Terminal plan: reads your class from the tab list and outlines the terminals, levers and device that are yours in
 * the Goldor section you're in (the M7 Guides community plan). Each one drops off once it's done, by you or anyone.</li>
 * <li>PY crush timer: a big countdown to crushing Storm under the purple pillar, from his "ENERGY HEED MY CALL" line.</li>
 * <li>A box with Storm's pad tick and lightning, the countdown to terminals opening, Goldor's death tick and the
 * section's terminals, levers, device and gate.</li>
 * <li>Terminal times: every terminal you do is timed, with a best for each kind.</li>
 * <li>P3 report card when the Core opens: section times against your bests, and who did what.</li>
 * </ul>
 */
public final class Goldor {
	enum Kind { TERMINAL, LEVER, DEVICE }

	record Task(int section, Kind kind, int number, double x, double y, double z) {
		String key() {
			return section + "|" + kind.name().charAt(0) + number;
		}

		String label() {
			return switch (kind) {
				case TERMINAL -> "Terminal " + number;
				case LEVER -> "Lever " + number;
				case DEVICE -> DEVICE_NAMES[number - 1];
			};
		}
	}

	static final String[] DEVICE_NAMES = {"Simon Says", "Lights On", "Arrow Align", "Sharp Shooter"};
	static final String[] CLASSES = {"Healer", "Mage", "Berserk", "Archer", "Tank"};
	static final int[] CLASS_COLOURS = {0xFFFF55FF, 0xFF55FFFF, 0xFFFF5555, 0xFFFFAA00, 0xFF55FF55};
	static final String[] CLASS_CHOICES = {"Auto (tab list)", "Healer", "Mage", "Berserk", "Archer", "Tank"};
	static final String[] PRESETS = {"M7 Guides", "Everything"};

	/** Where everything is (terminal and lever positions are the block you click; device spots are where you stand). */
	static final List<Task> TASKS = List.of(
			t(1, 1, 111, 113, 73), t(1, 2, 111, 119, 79), t(1, 3, 89, 112, 92), t(1, 4, 89, 122, 101),
			new Task(1, Kind.DEVICE, 1, 108.0, 120.0, 94.0), l(1, 1, 106, 123, 113), l(1, 2, 94, 123, 113),
			t(2, 1, 68, 109, 121), t(2, 2, 59, 120, 122), t(2, 3, 47, 109, 121), t(2, 4, 39, 108, 143), t(2, 5, 40, 124, 122),
			new Task(2, Kind.DEVICE, 2, 60.5, 132.0, 139.0), l(2, 1, 23, 131, 138), l(2, 2, 27, 123, 127),
			t(3, 1, -3, 109, 112), t(3, 2, -3, 119, 93), t(3, 3, 19, 123, 93), t(3, 4, -3, 109, 77),
			new Task(3, Kind.DEVICE, 3, 2.5, 120.0, 77.5), l(3, 1, 2, 121, 55), l(3, 2, 14, 121, 55),
			t(4, 1, 41, 109, 29), t(4, 2, 44, 121, 29), t(4, 3, 67, 109, 29), t(4, 4, 72, 115, 48),
			new Task(4, Kind.DEVICE, 4, 63.5, 127.0, 35.5), l(4, 1, 84, 120, 34), l(4, 2, 86, 127, 46));

	/**
	 * The M7 Guides plan: for each section, what each class does (in CLASSES order: Healer, Mage, Berserk, Archer,
	 * Tank). T = terminal, D = device, L = lever. Where two classes share something, whoever's free takes it.
	 */
	static final String[][] PLAN = {
			{"D1", "L1 L2", "T3 T1", "T4 T3", "T2 T1"},
			{"D2 L1 L2", "T2 D2", "T5 T3 L2", "T4 L2", "T1 T3 L2"},
			{"T2 D3 L2", "", "T3 D3", "T4 L1 L2", "T1 L1 L2"},
			{"T4 L1 L2", "", "T3 D4 L1 L2", "T2", "T1 T3"}};

	private static Task t(int s, int n, int x, int y, int z) {
		return new Task(s, Kind.TERMINAL, n, x + 0.5, y, z + 0.5);
	}

	private static Task l(int s, int n, int x, int y, int z) {
		return new Task(s, Kind.LEVER, n, x + 0.5, y, z + 0.5);
	}

	// ---------- chat ----------

	static final Pattern STORM_START = Pattern.compile("^\\[BOSS] Storm: Pathetic Maxor, just like expected\\.$");
	static final Pattern STORM_PY = Pattern.compile("^\\[BOSS] Storm: (?:ENERGY HEED MY CALL|THUNDER LET ME BE YOUR CATALYST)!$");
	static final Pattern STORM_END = Pattern.compile("^\\[BOSS] Storm: I should have known that I stood no chance\\.$");
	static final Pattern GOLDOR_START = Pattern.compile("^\\[BOSS] Goldor: Who dares trespass into my domain\\?$");
	static final Pattern CORE = Pattern.compile("^The Core entrance is opening!$");
	static final Pattern GATE = Pattern.compile("^The gate has been destroyed!$");
	static final Pattern DONE = Pattern.compile("^(\\w{1,16}) (?:activated|completed) a (terminal|lever|device)! \\((\\d)/(\\d)\\)$");
	/** A tab list player line in a dungeon: "[312] Kakuri18 ♲ (Mage L)". */
	static final Pattern TAB_CLASS = Pattern.compile("^\\s*(?:\\[\\d+]\\s+)?(?:\\[[^\\]]+]\\s+)?(\\w{1,16})\\b[^()]*\\((Healer|Mage|Berserk|Archer|Tank|DEAD|EMPTY)\\b");

	static final long PY_TICKS = 55, PAD_CYCLE = 20, LIGHTNING_TICKS = 520, START_TICKS = 64, GOLDOR_CYCLE = 60;

	// ---------- state ----------

	/** 0 nothing, 2 Storm, 3 Goldor (from Storm's death to the Core opening). */
	static int phase;
	static int section;
	static int terms, levers;
	static boolean device, gate, complete;
	static Ticks.Mark stormAt, pyAt, startAt, p3At;
	static boolean pyTriggered;
	static long p3StartMs;
	static final List<Long> sectionEnds = new ArrayList<>();
	/** Player → {terminals, levers, devices} this P3. */
	static final Map<String, int[]> tallies = new LinkedHashMap<>();
	/** Player → class, from the tab list (a dead player keeps their class). */
	static final Map<String, String> party = new HashMap<>();
	/** Task keys that are done, and ones seen waiting (for the done-by-name fallback). */
	static final Set<String> done = new HashSet<>(), seenWaiting = new HashSet<>();
	/** Your terminal times this P3 (type, ms). */
	static final List<Object[]> myTimes = new ArrayList<>();
	private static ClientLevel lastLevel;
	private static boolean levelSeen;
	private static int ticks;
	private static long lastPyBeep = Long.MIN_VALUE;

	private Goldor() {
	}

	static void reset() {
		phase = 0;
		section = 0;
		resetSection();
		stormAt = pyAt = startAt = p3At = null;
		pyTriggered = false;
		sectionEnds.clear();
		tallies.clear();
		done.clear();
		seenWaiting.clear();
		myTimes.clear();
		boxes.clear();
		labels.clear();
		colours.clear();
		termType = null;
	}

	private static void resetSection() {
		terms = levers = 0;
		device = gate = complete = false;
	}

	static String me() {
		Minecraft mc = Minecraft.getInstance();
		return mc.player == null ? "" : mc.player.getName().getString();
	}

	/** Your class: the one picked in settings, or the tab list's (null if it can't tell). */
	static String myClass() {
		int pick = Math.floorMod(Config.get().dungeonClass, CLASS_CHOICES.length);
		if (pick > 0) return CLASSES[pick - 1];
		return party.get(me());
	}

	static int classIndex(String cls) {
		for (int i = 0; i < CLASSES.length; i++) if (CLASSES[i].equalsIgnoreCase(cls)) return i;
		return -1;
	}

	static int classColour(String cls) {
		int i = classIndex(cls);
		return i < 0 ? 0xFFAAAAAA : CLASS_COLOURS[i];
	}

	/** What the plan gives this class in this section. */
	static List<Task> assigned(int sec, String cls) {
		List<Task> out = new ArrayList<>();
		boolean all = Math.floorMod(Config.get().goldorPreset, PRESETS.length) == 1;
		int ci = classIndex(cls);
		if (sec < 1 || sec > 4 || (!all && ci < 0)) return out;
		Set<String> mine = new HashSet<>();
		if (!all) for (String s : PLAN[sec - 1][ci].split(" ")) if (!s.isEmpty()) mine.add(s);
		for (Task t : TASKS) {
			if (t.section() != sec) continue;
			if (all || mine.contains("" + t.kind().name().charAt(0) + t.number())) out.add(t);
		}
		return out;
	}

	/** Every chat line (clean). */
	static void onChat(String line) {
		Config c = Config.get();
		if (!c.goldorEnabled) return;
		if (STORM_START.matcher(line).matches()) {
			phase = 2;
			stormAt = Ticks.mark();
			pyTriggered = false;
			pyAt = null;
			return;
		}
		if (STORM_PY.matcher(line).matches()) {
			if (!pyTriggered && phase == 2) {
				pyTriggered = true;
				pyAt = Ticks.mark();
				lastPyBeep = Long.MIN_VALUE;
			}
			return;
		}
		if (STORM_END.matcher(line).matches()) {
			phase = 3;
			section = 0;
			stormAt = pyAt = null;
			startAt = Ticks.mark();
			return;
		}
		if (GOLDOR_START.matcher(line).matches()) {
			phase = 3;
			section = 1;
			resetSection();
			p3At = Ticks.mark();
			p3StartMs = System.currentTimeMillis();
			sectionEnds.clear();
			tallies.clear();
			done.clear();
			seenWaiting.clear();
			myTimes.clear();
			return;
		}
		if (phase != 3 || section == 0) return;
		Matcher m = DONE.matcher(line);
		if (m.matches()) {
			String who = m.group(1), what = m.group(2);
			int n = Integer.parseInt(m.group(3)), of = Integer.parseInt(m.group(4));
			int[] tally = tallies.computeIfAbsent(who, k -> new int[3]);
			tally[what.equals("terminal") ? 0 : what.equals("lever") ? 1 : 2]++;
			if (what.equals("terminal") && who.equals(me())) timedTerminal();
			switch (what) {
				case "terminal" -> terms++;
				case "lever" -> levers++;
				default -> {
					device = true;
					done.add(section + "|D" + section);
				}
			}
			if (n >= of) {
				if (gate || section == 4) nextSection();
				else complete = true;
			}
			return;
		}
		if (GATE.matcher(line).matches()) {
			gate = true;
			if (complete) nextSection();
			return;
		}
		if (CORE.matcher(line).matches()) {
			while (sectionEnds.size() < 4) sectionEnds.add(System.currentTimeMillis());
			finishP3();
		}
	}

	private static void nextSection() {
		if (section >= 4) return;
		sectionEnds.add(System.currentTimeMillis());
		section++;
		resetSection();
	}

	// ---------- every tick ----------

	static void tick(Minecraft mc) {
		ticks++;
		if (mc.level != lastLevel) {
			if (levelSeen) reset();   // a new world (or server): nothing carries over
			lastLevel = mc.level;
			levelSeen = true;
		}
		Config c = Config.get();
		if (!c.goldorEnabled || mc.player == null || mc.level == null) {
			if (!boxes.isEmpty() || !labels.isEmpty()) clearMarkers(mc);
			return;
		}
		if (ticks % 20 == 0) readClasses();
		watchTerminalScreen(mc);
		pyBeeps();
		if (phase == 3 && section > 0) {
			if (ticks % 5 == 0) checkStands(mc);
			markers(mc);
		} else if (!boxes.isEmpty() || !labels.isEmpty()) clearMarkers(mc);
	}

	/** Classes from the tab list's player lines. */
	static void readClasses() {
		for (String s : Hypixel.tab) {
			Matcher m = TAB_CLASS.matcher(s);
			if (!m.find()) continue;
			String cls = m.group(2);
			if (cls.equals("DEAD") || cls.equals("EMPTY")) continue;
			party.put(m.group(1), cls);
		}
	}

	/** Beeps on the last two seconds of the PY timer and a chime on the crush. */
	private static void pyBeeps() {
		if (pyAt == null || !Config.get().pyTimer) return;
		long left = PY_TICKS - Ticks.since(pyAt);
		long beat = left > 0 ? (left + 19) / 20 : 0;   // 3, 2, 1, then 0 for the crush
		if (left < -40) {
			pyAt = null;
			return;
		}
		if (beat != lastPyBeep && beat <= 2) {
			lastPyBeep = beat;
			if (beat == 0) Fishing.blip(SoundEvents.NOTE_BLOCK_PLING.value(), 1.6f, 1f);
			else Fishing.blip(SoundEvents.NOTE_BLOCK_HAT.value(), 1.4f, 0.8f);
		}
	}

	/**
	 * Hypixel marks each terminal, device and lever with an invisible armor stand: "Inactive Terminal", "Inactive" or
	 * "Not Activated" until it's done, then renamed ("Terminal Active", "Active"...). Nothing there leaves the last
	 * answer alone (it might just not be loaded yet).
	 */
	private static void checkStands(Minecraft mc) {
		for (Task t : TASKS) {
			if (t.section() != section || done.contains(t.key())) continue;
			double r = t.kind() == Kind.DEVICE ? 4 : 2;
			AABB box = new AABB(t.x() - r, t.y() - 2, t.z() - r, t.x() + r, t.y() + 3, t.z() + r);
			List<String> names = new ArrayList<>();
			for (ArmorStand a : mc.level.getEntitiesOfClass(ArmorStand.class, box)) {
				if (Routes.isMarker(a.getId())) continue;
				String n = ChatFormatting.stripFormatting(a.getName().getString());
				if (n == null || n.isBlank() || n.equals("Armor Stand")) continue;
				names.add(n);
			}
			judge(t, names);
		}
	}

	/** Decides from the names of the stands next to a task: still waiting, done, or no news. */
	static void judge(Task t, List<String> names) {
		boolean waiting = false, finished = false;
		for (String n : names) {
			if (n.contains("Inactive") || n.contains("Not Activated") || n.contains("CLICK HERE")) waiting = true;
			else if (n.contains("Active") || n.contains("Activated") || seenWaiting.contains(t.key())) finished = true;
		}
		if (waiting) seenWaiting.add(t.key());
		else if (finished) done.add(t.key());
	}

	// ---------- markers ----------

	private static final Map<String, Shulker> boxes = new HashMap<>();
	private static final Map<String, ArmorStand> labels = new HashMap<>();
	private static final Map<Integer, Integer> colours = new HashMap<>();

	/** What should be outlined right now. */
	static List<Task> wanted() {
		Config c = Config.get();
		String cls = myClass();
		if (!c.terminalPlan || phase != 3 || section < 1) return List.of();
		List<Task> out = new ArrayList<>();
		for (Task t : assigned(section, cls)) if (!done.contains(t.key())) out.add(t);
		return out;
	}

	private static void markers(Minecraft mc) {
		List<Task> want = wanted();
		Set<String> keys = new HashSet<>();
		String cls = myClass();
		int col = cls == null ? 0xFFFFFFFF : classColour(cls);
		for (Task t : want) {
			keys.add(t.key());
			if (boxes.containsKey(t.key())) continue;
			Shulker s = new Shulker(EntityTypes.SHULKER, mc.level);
			s.setId(Routes.newMarkerId());
			s.setPos(t.x(), t.y(), t.z());
			s.setInvisible(true);
			s.setNoGravity(true);
			s.setSilent(true);
			mc.level.addEntity(s);
			boxes.put(t.key(), s);
			colours.put(s.getId(), col & 0xFFFFFF);
			ArmorStand a = new ArmorStand(EntityTypes.ARMOR_STAND, mc.level);
			a.setId(Routes.newMarkerId());
			a.setPos(t.x(), t.y() + 1.3, t.z());
			a.setInvisible(true);
			a.setNoGravity(true);
			a.setSilent(true);
			a.setCustomName(Component.literal("★ " + t.label()).withStyle(style(cls), ChatFormatting.BOLD));
			a.setCustomNameVisible(true);
			mc.level.addEntity(a);
			labels.put(t.key(), a);
		}
		for (String k : new ArrayList<>(boxes.keySet())) {
			if (keys.contains(k)) continue;
			Shulker s = boxes.remove(k);
			colours.remove(s.getId());
			mc.level.removeEntity(s.getId(), Entity.RemovalReason.DISCARDED);
			ArmorStand a = labels.remove(k);
			if (a != null) mc.level.removeEntity(a.getId(), Entity.RemovalReason.DISCARDED);
		}
	}

	private static ChatFormatting style(String cls) {
		return switch (cls == null ? "" : cls) {
			case "Healer" -> ChatFormatting.LIGHT_PURPLE;
			case "Mage" -> ChatFormatting.AQUA;
			case "Berserk" -> ChatFormatting.RED;
			case "Archer" -> ChatFormatting.GOLD;
			case "Tank" -> ChatFormatting.GREEN;
			default -> ChatFormatting.WHITE;
		};
	}

	static void clearMarkers(Minecraft mc) {
		if (mc.level != null) {
			for (Shulker s : boxes.values()) mc.level.removeEntity(s.getId(), Entity.RemovalReason.DISCARDED);
			for (ArmorStand a : labels.values()) mc.level.removeEntity(a.getId(), Entity.RemovalReason.DISCARDED);
		}
		boxes.clear();
		labels.clear();
		colours.clear();
	}

	/** Outline colour for the terminal boxes (0 for anything else). */
	static int colour(Entity e) {
		Integer c = colours.get(e.getId());
		return c == null ? 0 : c;
	}

	// ---------- terminal times ----------

	static final String[][] TERM_TYPES = {
			{"Click in order!", "Numbers"}, {"Select all the", "Colours"}, {"What starts with", "Starts with"},
			{"Correct all the panes!", "Panes"}, {"Change all to same color!", "Rubix"}, {"Click the button on time!", "Melody"}};
	static String termType;
	static long termOpenAt, termClosedAt;

	static String termTypeOf(String title) {
		if (title == null) return null;
		for (String[] t : TERM_TYPES) if (title.startsWith(t[0])) return t[1];
		return null;
	}

	private static void watchTerminalScreen(Minecraft mc) {
		String title = null;
		if (mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> s) title = ChatFormatting.stripFormatting(s.getTitle().getString());
		screenTitle(title, System.currentTimeMillis());
	}

	/** The open menu's title each tick (null when none). */
	static void screenTitle(String title, long now) {
		String type = termTypeOf(title);
		if (type != null) {
			if (!type.equals(termType) || termClosedAt > 0) {
				termType = type;
				termOpenAt = now;
				termClosedAt = 0;
			}
		} else if (termType != null) {
			if (termClosedAt == 0) termClosedAt = now;
			else if (now - termClosedAt > 1500) termType = null;
		}
	}

	/** You finished a terminal: how long it took, against your best for that kind. */
	private static void timedTerminal() {
		long now = System.currentTimeMillis();
		if (termType == null || termOpenAt == 0) return;
		long end = termClosedAt > 0 ? termClosedAt : now;
		long ms = Math.max(0, end - termOpenAt);
		String type = termType;
		termType = null;
		if (ms <= 0 || ms > 60_000) return;
		myTimes.add(new Object[]{type, ms});
		Config c = Config.get();
		Long pb = c.termPbs.get(type);
		boolean best = pb == null || ms < pb;
		if (best) {
			c.termPbs.put(type, ms);
			Config.save();
		}
		if (ms < 2000) Trophies.unlock("term_fast");
		if (c.termTimesChat) {
			Trackers.chat(Component.literal("[SZ] " + type + " terminal ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal(secs(ms)).withStyle(best ? ChatFormatting.GOLD : ChatFormatting.AQUA))
					.append(Component.literal(best ? (pb == null ? " · first one timed" : " · NEW PB (was " + secs(pb) + ")") : " · PB " + secs(pb)).withStyle(best ? ChatFormatting.GOLD : ChatFormatting.GRAY)));
		}
	}

	static String secs(long ms) {
		return String.format(Locale.ROOT, "%.2fs", ms / 1000.0);
	}

	static String ticksText(long t) {
		return String.format(Locale.ROOT, "%.1fs", Math.max(0, t) / 20.0);
	}

	// ---------- the report card ----------

	record Row(String name, String cls, int terms, int levers, int devices) {
		int total() {
			return terms + levers + devices;
		}
	}

	static final class Report {
		final String floor;
		final long total;
		final long[] splits = new long[4];
		final Long[] pbs = new Long[4];
		final Long totalPb;
		final List<Row> rows = new ArrayList<>();
		final List<Object[]> times;

		Report(String floor, long total, Long totalPb, List<Object[]> times) {
			this.floor = floor;
			this.total = total;
			this.totalPb = totalPb;
			this.times = times;
		}
	}

	static Report report;
	static long reportAt;

	private static void finishP3() {
		Config c = Config.get();
		long end = System.currentTimeMillis();
		String floor = Dungeons.floor.isEmpty() ? "F7" : Dungeons.floor;
		Report r = new Report(floor, end - p3StartMs, c.p3Pbs.get(floor + "|P3"), new ArrayList<>(myTimes));
		long prev = p3StartMs;
		for (int i = 0; i < 4; i++) {
			long e = i < sectionEnds.size() ? sectionEnds.get(i) : end;
			r.splits[i] = Math.max(0, e - prev);
			prev = e;
			r.pbs[i] = c.p3Pbs.get(floor + "|S" + (i + 1));
			if (p3StartMs > 0 && r.splits[i] > 0 && (r.pbs[i] == null || r.splits[i] < r.pbs[i])) c.p3Pbs.put(floor + "|S" + (i + 1), r.splits[i]);
		}
		if (p3StartMs > 0 && (r.totalPb == null || r.total < r.totalPb)) c.p3Pbs.put(floor + "|P3", r.total);
		for (Map.Entry<String, int[]> e : tallies.entrySet()) {
			int[] v = e.getValue();
			r.rows.add(new Row(e.getKey(), party.get(e.getKey()), v[0], v[1], v[2]));
		}
		r.rows.sort((a, b) -> b.total() != a.total() ? Integer.compare(b.total(), a.total()) : Integer.compare(b.terms(), a.terms()));
		Config.save();
		phase = 0;
		section = 0;
		Minecraft mc = Minecraft.getInstance();
		clearMarkers(mc);
		if (p3StartMs == 0) return;
		if (!r.rows.isEmpty() && r.rows.get(0).name().equals(me()) && r.rows.get(0).total() > 0) Trophies.unlock("p3_mvp");
		if (c.p3Report) {
			report = r;
			reportAt = System.currentTimeMillis();
		}
		// one line in chat too
		StringBuilder who = new StringBuilder();
		for (Row row : r.rows) {
			if (who.length() > 0) who.append(", ");
			who.append(row.name()).append(" ").append(row.terms()).append("T");
			if (row.levers() > 0) who.append(" ").append(row.levers()).append("L");
			if (row.devices() > 0) who.append(" ").append(row.devices()).append("D");
		}
		Trackers.chat(Component.literal("[SZ] P3 " + Dungeons.clock(r.total) + (r.totalPb != null ? (r.total < r.totalPb ? " · NEW PB" : " · PB " + Dungeons.clock(r.totalPb)) : "")).withStyle(r.totalPb == null || r.total < r.totalPb ? ChatFormatting.GOLD : ChatFormatting.YELLOW)
				.append(Component.literal(who.length() > 0 ? " · " + who : "").withStyle(ChatFormatting.GRAY)));
	}

	/** /sz p3 test: a sample report card and PY timer. */
	static void test() {
		Report r = new Report("M7", 74_300, 71_900L, List.of(new Object[]{"Rubix", 2_310L}, new Object[]{"Numbers", 1_840L}, new Object[]{"Panes", 1_270L}));
		long[] s = {17_200, 21_900, 16_800, 18_400};
		Long[] pb = {17_900L, 20_100L, 17_300L, 16_600L};
		for (int i = 0; i < 4; i++) {
			r.splits[i] = s[i];
			r.pbs[i] = pb[i];
		}
		String me = me().isEmpty() ? "You" : me();
		r.rows.add(new Row(me, myClass() == null ? "Mage" : myClass(), 5, 1, 1));
		r.rows.add(new Row("Healer_Main", "Healer", 3, 4, 2));
		r.rows.add(new Row("TankyBoi", "Tank", 4, 2, 0));
		r.rows.add(new Row("ArrowGod", "Archer", 4, 3, 0));
		r.rows.add(new Row("BerserkBob", "Berserk", 2, 2, 1));
		r.rows.sort((a, b) -> Integer.compare(b.total(), a.total()));
		report = r;
		reportAt = System.currentTimeMillis();
		pyAt = Ticks.mark();
		lastPyBeep = Long.MIN_VALUE;
		pyTest = true;
	}

	private static boolean pyTest;

	// ---------- /sz p3 ----------

	static void show(FabricClientCommandSource src) {
		String cls = myClass();
		int pick = Math.floorMod(Config.get().dungeonClass, CLASS_CHOICES.length);
		src.sendFeedback(Component.literal("[SZ] P3 terminal plan · " + PRESETS[Math.floorMod(Config.get().goldorPreset, PRESETS.length)] + " · your class: "
				+ (cls == null ? "unknown (read from the tab list in a dungeon, or pick one in /sz → Dungeons)" : cls + (pick == 0 ? " (tab list)" : " (picked)"))).withStyle(ChatFormatting.GOLD));
		for (int s = 1; s <= 4; s++) {
			List<Task> mine = assigned(s, cls == null ? "" : cls);
			StringBuilder b = new StringBuilder();
			for (Task t : mine) b.append(b.length() == 0 ? "" : ", ").append(t.label());
			String text = cls == null ? "—" : b.length() == 0 ? "nothing: head for the Core" : b.toString();
			src.sendFeedback(Component.literal("  Section " + s + ": ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal(text).withStyle(style(cls))));
		}
		Map<String, Long> pbs = Config.get().termPbs;
		if (!pbs.isEmpty()) {
			StringBuilder b = new StringBuilder();
			for (String[] t : TERM_TYPES) if (pbs.containsKey(t[1])) b.append(b.length() == 0 ? "" : " · ").append(t[1]).append(" ").append(secs(pbs.get(t[1])));
			src.sendFeedback(Component.literal("  Terminal bests: " + b).withStyle(ChatFormatting.AQUA));
		}
	}

	// ---------- HUD box ----------

	static boolean visible() {
		Config c = Config.get();
		return c.goldorEnabled && c.goldorBox.enabled && (phase == 2 || phase == 3);
	}

	static List<Stonks.Line> hudLines(boolean preview) {
		List<Stonks.Line> out = new ArrayList<>();
		if (preview && phase == 0) {
			out.add(new Stonks.Line("P3 · Section 2/4 · 0:41", Stonks.GOLD));
			out.add(new Stonks.Line("Terms 3/5 · Levers 1/2", Stonks.WHITE));
			out.add(new Stonks.Line("Device ✔ · Gate ✘", Stonks.WHITE));
			out.add(new Stonks.Line("Goldor tick 1.6s", Stonks.GREEN));
			out.add(new Stonks.Line("Mage: Terminal 2 · Lights On", Stonks.AQUA));
			return out;
		}
		if (phase == 2) {
			long since = Ticks.since(stormAt);
			out.add(new Stonks.Line("Storm", Stonks.GOLD));
			if (since >= 0) {
				long pad = PAD_CYCLE - 1 - (since % PAD_CYCLE);
				out.add(new Stonks.Line("Pad tick " + ticksText(pad), pad < 6 ? Stonks.RED : Stonks.AQUA));
				long light = LIGHTNING_TICKS - since;
				if (light >= 0) out.add(new Stonks.Line("Lightning " + ticksText(light), light < 100 ? Stonks.RED : Stonks.WHITE));
			}
			if (pyAt != null) {
				long left = PY_TICKS - Ticks.since(pyAt);
				out.add(new Stonks.Line(left > 0 ? "PY crush in " + ticksText(left) : "CRUSH PY NOW", left > 0 ? 0xFFD38CFF : Stonks.GREEN));
			}
			return out;
		}
		// phase 3
		if (section == 0) {
			long left = START_TICKS - Ticks.since(startAt);
			out.add(new Stonks.Line("Goldor", Stonks.GOLD));
			out.add(new Stonks.Line(left > 0 ? "Terminals open in " + ticksText(left) : "Terminals open", left > 0 ? Stonks.WHITE : Stonks.GREEN));
			return out;
		}
		long took = System.currentTimeMillis() - p3StartMs;
		out.add(new Stonks.Line("P3 · Section " + section + "/4 · " + Dungeons.clock(took), Stonks.GOLD));
		int termsOf = section == 2 ? 5 : 4;
		out.add(new Stonks.Line("Terms " + terms + "/" + termsOf + " · Levers " + levers + "/2", terms >= termsOf && levers >= 2 ? Stonks.GREEN : Stonks.WHITE));
		out.add(new Stonks.Line("Device " + (device ? "✔" : "✘") + (section < 4 ? " · Gate " + (gate ? "✔" : "✘") : ""), device ? Stonks.GREEN : Stonks.WHITE));
		long tick = GOLDOR_CYCLE - 1 - (Math.max(0, Ticks.since(p3At)) % GOLDOR_CYCLE);
		out.add(new Stonks.Line("Goldor tick " + ticksText(tick), tick < 20 ? Stonks.RED : tick < 40 ? Stonks.GOLD : Stonks.GREEN));
		String cls = myClass();
		if (cls != null && Config.get().terminalPlan) {
			List<Task> mine = assigned(section, cls);
			if (mine.isEmpty()) out.add(new Stonks.Line(cls + ": nothing here, go to the Core", classColour(cls)));
			else {
				StringBuilder b = new StringBuilder(cls + ":");
				boolean allDone = true;
				for (Task t : mine) {
					boolean d = done.contains(t.key());
					allDone &= d;
					b.append(" ").append(d ? "✔" : "").append(t.label().replace("Terminal ", "T").replace("Lever ", "L"));
				}
				out.add(new Stonks.Line(b.toString(), allDone ? Stonks.GREEN : classColour(cls)));
			}
		}
		return out;
	}

	// ---------- drawing: PY countdown and the report card ----------

	static void render(GuiGraphicsExtractor g, Font font) {
		Config c = Config.get();
		if (!c.goldorEnabled) return;
		if (pyAt != null && c.pyTimer) drawPy(g, font);
		if (report != null) drawReport(g, font);
	}

	private static void drawPy(GuiGraphicsExtractor g, Font font) {
		long left = PY_TICKS - Ticks.since(pyAt);
		if (left < -30) {
			pyAt = null;
			pyTest = false;
			return;
		}
		int w = g.guiWidth(), h = g.guiHeight();
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(w / 2f, h / 2f - 52);
		int purple = 0xFFC77DFF;
		if (left > 0) {
			float frac = left / (float) PY_TICKS;
			DropCard.centred(g, font, pyTest ? "PY CRUSH (test)" : "PY CRUSH", -16, 0.8f, purple);
			String num = String.format(Locale.ROOT, "%.1f", left / 20.0);
			float sc = 2.6f + (left % 20 > 15 ? 0.3f : 0);
			pose.pushMatrix();
			pose.scale(sc, sc);
			g.centeredText(font, num, 0, -3, left <= 20 ? 0xFFFF6B6B : left <= 40 ? 0xFFFFD34D : 0xFFFFFFFF);
			pose.popMatrix();
			int bw = 120, bx = -bw / 2, by = 14;
			g.fill(bx - 1, by - 1, bx + bw + 1, by + 5, 0xC0000000);
			int fillW = Math.round(bw * frac);
			int col = left <= 20 ? 0xFFFF5555 : left <= 40 ? 0xFFFFC14D : purple;
			g.fill(bx, by, bx + fillW, by + 4, col);
			g.fill(bx, by, bx + fillW, by + 1, DropCard.mix(col, 0xFFFFFFFF, 0.5f));
			// a tick mark every second
			for (int i = 1; i < 3; i++) {
				int tx = bx + Math.round(bw * (i * 20f / PY_TICKS));
				g.fill(tx, by, tx + 1, by + 4, 0x80000000);
			}
		} else {
			boolean on = (-left / 4) % 2 == 0;
			pose.pushMatrix();
			pose.scale(3.2f, 3.2f);
			g.centeredText(font, "CRUSH!", 0, -3, on ? purple : 0xFFFFFFFF);
			pose.popMatrix();
		}
		pose.popMatrix();
	}

	static final long REPORT_FOR = 14_000;

	private static void drawReport(GuiGraphicsExtractor g, Font font) {
		Report r = report;
		long t = System.currentTimeMillis() - reportAt;
		if (t > REPORT_FOR + 400) {
			report = null;
			return;
		}
		float alpha = t > REPORT_FOR ? 1 - (t - REPORT_FOR) / 400f : 1;
		float in = (float) DropCard.easeOutCubic(t / 260.0);
		int pw = 196, rows = r.rows.size(), ph = 56 + rows * 11 + (r.times.isEmpty() ? 2 : 12);
		int x = Math.round(8 - (1 - in) * (pw + 12)), y = g.guiHeight() / 2 - ph / 2;
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		Hud.panel(g, 0, 0, pw, ph, 0.94f * alpha, 0x1A1610, 0x0C0A07);
		g.fillGradient(0, 0, pw, 13, a(0xFF8A6A1E, alpha), a(0xFF3E2F0C, alpha));
		g.fill(0, 13, pw, 14, a(0xFFFFD34D, alpha));
		g.text(font, "⚔ P3 REPORT · " + r.floor, 5, 3, a(0xFFFFF1C2, alpha));
		String tot = Dungeons.clock(r.total);
		boolean pb = r.totalPb == null || r.total < r.totalPb;
		g.text(font, tot, pw - 5 - font.width(tot), 3, a(pb ? 0xFF6BE07A : 0xFFFFFFFF, alpha));
		String vs = r.totalPb == null ? "first timed P3" : pb ? "NEW PB · was " + Dungeons.clock(r.totalPb) : "PB " + Dungeons.clock(r.totalPb) + " · +" + secsShort(r.total - r.totalPb);
		small(g, font, vs, pw - 5 - font.width(vs) * 0.6f, 16, 0.6f, a(pb ? 0xFFFFD34D : 0xFF9AA0B4, alpha));

		// four section tiles
		int tw = (pw - 10 - 9) / 4;
		for (int i = 0; i < 4; i++) {
			int tx = 5 + i * (tw + 3), ty = 24;
			Long p = r.pbs[i];
			boolean better = p == null || r.splits[i] <= p;
			g.fill(tx, ty, tx + tw, ty + 20, a(0xFF14120E, alpha));
			g.fill(tx, ty + 19, tx + tw, ty + 20, a(better ? 0xFF55FF55 : 0xFFFF5555, alpha));
			small(g, font, "S" + (i + 1), tx + 3, ty + 2, 0.6f, a(0xFF9AA0B4, alpha));
			small(g, font, secsShort(r.splits[i]), tx + 3, ty + 9, 0.8f, a(0xFFFFFFFF, alpha));
			if (p != null) {
				String d = (r.splits[i] <= p ? "-" : "+") + secsShort(Math.abs(r.splits[i] - p));
				small(g, font, d, tx + tw - 3 - font.width(d) * 0.55f, ty + 2, 0.55f, a(better ? 0xFF6BE07A : 0xFFFF8A8A, alpha));
			}
		}
		// who did what
		int ry = 50;
		int[] cols = {pw - 64, pw - 39, pw - 14};
		String[] heads = {"TERMS", "LEVERS", "DEVICES"};
		for (int k = 0; k < 3; k++) small(g, font, heads[k], cols[k] - font.width(heads[k]) * 0.25f, ry - 3, 0.5f, a(0xFF6E7486, alpha));
		String me = me();
		for (int i = 0; i < rows; i++) {
			Row row = r.rows.get(i);
			int yy = ry + 4 + i * 11;
			if (row.name().equals(me)) g.fill(3, yy - 2, pw - 3, yy + 9, a(0xFF2A2416, alpha));
			int cc = classColour(row.cls());
			g.fill(6, yy, 14, yy + 8, a(cc, alpha));
			small(g, font, row.cls() == null ? "?" : row.cls().substring(0, 1), 8.2f, yy + 1, 0.8f, a(0xFF000000, alpha));
			String name = (i == 0 && row.total() > 0 ? "♛ " : "") + row.name();
			small(g, font, name, 18, yy + 1, 0.8f, a(i == 0 ? 0xFFFFD34D : 0xFFE6DDF5, alpha));
			int[] v = {row.terms(), row.levers(), row.devices()};
			for (int k = 0; k < 3; k++) {
				String n = String.valueOf(v[k]);
				small(g, font, n, cols[k] - font.width(n) * 0.4f, yy + 1, 0.8f, a(v[k] == 0 ? 0xFF5E6474 : 0xFFFFFFFF, alpha));
			}
		}
		if (!r.times.isEmpty()) {
			long sum = 0, best = Long.MAX_VALUE;
			String bestType = "";
			for (Object[] o : r.times) {
				long ms = (Long) o[1];
				sum += ms;
				if (ms < best) {
					best = ms;
					bestType = (String) o[0];
				}
			}
			String s = "Your terminals: " + r.times.size() + " · avg " + secs(sum / r.times.size()) + " · fastest " + bestType + " " + secs(best);
			small(g, font, s, 6, ph - 10, 0.6f, a(0xFF55FFFF, alpha));
		}
		pose.popMatrix();
	}

	static String secsShort(long ms) {
		return ms >= 60_000 ? Dungeons.clock(ms) : String.format(Locale.ROOT, "%.1fs", ms / 1000.0);
	}

	private static void small(GuiGraphicsExtractor g, Font font, String s, float x, float y, float sc, int col) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(sc, sc);
		g.text(font, s, 0, 0, col);
		g.pose().popMatrix();
	}

	private static int a(int col, float alpha) {
		return DropCard.a(col, alpha);
	}
}
