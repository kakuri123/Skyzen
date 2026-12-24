package dev.skyzen;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Boxes, rings, beams and labels drawn in the world with Minecraft's own marker shapes. They used to be particles, which
 * Minecraft skips completely with Particles on Minimal and never draws past 32 blocks. These always show, and through
 * walls if asked. Call from a client tick; each mark lasts until the next tick, so keep calling while it should show.
 */
public final class Marks {
	private Marks() {
	}

	/** How many shapes were drawn since the counter was last cleared (for tests and /sz check). */
	static long drawn;
	private static boolean failed;

	private static void draw(boolean seeThrough, java.util.function.Supplier<GizmoProperties> shape) {
		try (Gizmos.TemporaryCollection ignored = Minecraft.getInstance().collectPerTickGizmos()) {
			GizmoProperties p = shape.get();
			if (seeThrough) p.setAlwaysOnTop();
			drawn++;
		} catch (RuntimeException e) {
			if (!failed) SkyzenClient.LOGGER.warn("[Skyzen] Could not draw a marker", e);
			failed = true;
		}
	}

	static int alpha(int rgb, int a) {
		return (a << 24) | (rgb & 0xFFFFFF);
	}

	/** An outlined, lightly filled box. */
	static void box(double x0, double y0, double z0, double x1, double y1, double z1, int rgb, float width, boolean seeThrough) {
		draw(seeThrough, () -> Gizmos.cuboid(new AABB(x0, y0, z0, x1, y1, z1), GizmoStyle.strokeAndFill(alpha(rgb, 0xFF), width, alpha(rgb, 0x38))));
	}

	/** A flat, see-through patch on the floor. */
	static void slab(double x0, double y, double z0, double x1, double z1, int rgb) {
		draw(true, () -> Gizmos.cuboid(new AABB(x0, y, z0, x1, y + 0.02, z1), GizmoStyle.fill(alpha(rgb, 0x60))));
	}

	/** Only the outline. */
	static void outline(AABB b, int rgb, float width, boolean seeThrough) {
		draw(seeThrough, () -> Gizmos.cuboid(b, GizmoStyle.stroke(alpha(rgb, 0xFF), width)));
	}

	static void block(int x, int y, int z, int rgb, boolean seeThrough) {
		box(x, y, z, x + 1, y + 1, z + 1, rgb, 2.5f, seeThrough);
	}

	static void line(double x0, double y0, double z0, double x1, double y1, double z1, int argb, float width, boolean seeThrough) {
		draw(seeThrough, () -> Gizmos.line(new Vec3(x0, y0, z0), new Vec3(x1, y1, z1), argb, width));
	}

	/** A column of light: a thin see-through pillar with a bright core. */
	static void beam(double x, double y, double z, double height, int rgb) {
		draw(true, () -> Gizmos.cuboid(new AABB(x - 0.2, y, z - 0.2, x + 0.2, y + height, z + 0.2), GizmoStyle.fill(alpha(rgb, 0x50))));
		line(x, y, z, x, y + height, z, alpha(rgb, 0xFF), 3f, true);
	}

	/** A flat ring on the ground. */
	static void ring(double x, double y, double z, double r, int rgb, float width, boolean seeThrough) {
		int steps = Math.max(16, Math.min(72, (int) Math.ceil(2 * Math.PI * r / 1.5)));
		double px = x + r, pz = z;
		for (int i = 1; i <= steps; i++) {
			double a = 2 * Math.PI * i / steps, nx = x + r * Math.cos(a), nz = z + r * Math.sin(a);
			line(px, y, pz, nx, y, nz, alpha(rgb, 0xFF), width, seeThrough);
			px = nx;
			pz = nz;
		}
	}

	/** Words pinned to a spot in the world: where, what, and their colour. */
	private record Label(double x, double y, double z, String text, int rgb) {
	}

	/** This tick's labels while they're being added, and the finished set the HUD draws. */
	private static List<Label> next = new ArrayList<>(), labels = List.of();

	static void begin() {
		next = new ArrayList<>();
	}

	static void end() {
		labels = next;
		next = new ArrayList<>();
	}

	static void clear() {
		labels = List.of();
		next = new ArrayList<>();
	}

	/** Words over a spot in the world, drawn on the HUD so they stay sharp and the same size however far away it is. */
	static void label(String text, double x, double y, double z, int rgb) {
		if (!text.isEmpty()) next.add(new Label(x, y, z, text, rgb));
	}

	static int labelCount() {
		return labels.size();
	}

	/** Every frame: puts each label where its spot is on screen right now. Labels on top of each other step upwards. */
	static void render(GuiGraphicsExtractor g, Font font) {
		if (labels.isEmpty()) return;
		Minecraft mc = Minecraft.getInstance();
		Camera cam = mc.gameRenderer.mainCamera();
		Vec3 eye = cam.position();
		int w = g.guiWidth(), h = g.guiHeight();
		List<Label> order = new ArrayList<>(labels);
		order.sort(Comparator.comparingDouble(l -> eye.distanceToSqr(l.x(), l.y(), l.z())));
		List<int[]> taken = new ArrayList<>();
		for (Label l : order) {
			Vec3 p = new Vec3(l.x(), l.y(), l.z()), d = p.subtract(eye);
			if (d.x * cam.forwardVector().x() + d.y * cam.forwardVector().y() + d.z * cam.forwardVector().z() < 0.3) continue;   // behind you
			Vec3 s = mc.gameRenderer.projectPointToScreen(p);
			int x = (int) Math.round((s.x + 1) / 2 * w), y = (int) Math.round((1 - s.y) / 2 * h);
			int half = font.width(l.text()) / 2 + 3;
			if (x + half < 0 || x - half > w || y < -8 || y > h + 8) continue;
			boolean moved = true;
			for (int tries = 0; moved && tries < 8; tries++) {
				moved = false;
				for (int[] t : taken) {
					if (Math.abs(t[0] - x) < t[2] + half && Math.abs(t[1] - y) < 12) {
						y = t[1] - 12;
						moved = true;
					}
				}
			}
			taken.add(new int[]{x, y, half});
			g.fill(x - half, y - 6, x + half, y + 6, 0x90100D18);
			g.fill(x - half, y + 5, x + half, y + 6, alpha(l.rgb(), 0xC0));
			g.centeredText(font, l.text(), x, y - 4, alpha(DropCard.mix(l.rgb() | 0xFF000000, 0xFFFFFFFF, 0.25f), 0xFF));
		}
	}
}
