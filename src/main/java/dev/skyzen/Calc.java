package dev.skyzen;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/** /sz calc 64*1.2m + 500k: a calculator that understands k, m and b (and x for times). */
public final class Calc {
	private final String s;
	private int pos;

	private Calc(String s) {
		this.s = s;
	}

	/** The value of an expression; throws IllegalArgumentException with a short reason if it can't be read. */
	static double eval(String expr) {
		String t = expr.toLowerCase(Locale.ROOT).replace(",", "").replace("_", "").replace("×", "*").replace("÷", "/").replaceAll("\\s+", "");
		if (t.isEmpty()) throw new IllegalArgumentException("nothing to work out");
		Calc c = new Calc(t);
		double v = c.sum();
		if (c.pos < t.length()) throw new IllegalArgumentException("didn't understand \"" + t.substring(c.pos) + "\"");
		if (Double.isNaN(v) || Double.isInfinite(v)) throw new IllegalArgumentException("that doesn't come to a number");
		return v;
	}

	static Component command(String expr) {
		try {
			double v = eval(expr);
			if (expr.replace(" ", "").equals("9+10")) {
				Trophies.unlock("secret_sum");
				return Component.literal("[SZ] " + expr.trim() + " = ").withStyle(ChatFormatting.GRAY).append(Component.literal("21").withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD));
			}
			String exact = Math.abs(v) >= 1e15 ? String.format(Locale.ROOT, "%.4g", v)
					: v == Math.rint(v) ? String.format(Locale.ROOT, "%,d", (long) v) : String.format(Locale.ROOT, "%,.4f", v).replaceAll("0+$", "").replaceAll("\\.$", "");
			return Component.literal("[SZ] " + expr.trim() + " = ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal(exact).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD))
					.append(Component.literal(Math.abs(v) >= 1000 ? "  (" + Flips.coins(v) + ")" : "").withStyle(ChatFormatting.GOLD));
		} catch (IllegalArgumentException e) {
			return Component.literal("[SZ] Couldn't work that out: " + e.getMessage() + ". Try /sz calc 64*1.2m + 500k").withStyle(ChatFormatting.RED);
		}
	}

	private double sum() {
		double v = product();
		while (pos < s.length()) {
			char ch = s.charAt(pos);
			if (ch == '+') {
				pos++;
				v += product();
			} else if (ch == '-') {
				pos++;
				v -= product();
			} else break;
		}
		return v;
	}

	private double product() {
		double v = power();
		while (pos < s.length()) {
			char ch = s.charAt(pos);
			if (ch == '*' || ch == 'x') {
				pos++;
				v *= power();
			} else if (ch == '/') {
				pos++;
				double d = power();
				if (d == 0) throw new IllegalArgumentException("can't divide by 0");
				v /= d;
			} else if (ch == '%') {
				pos++;
				v /= 100;
			} else break;
		}
		return v;
	}

	private double power() {
		double base = unary();
		if (pos < s.length() && s.charAt(pos) == '^') {
			pos++;
			return Math.pow(base, power());
		}
		return base;
	}

	private double unary() {
		if (pos < s.length() && s.charAt(pos) == '-') {
			pos++;
			return -unary();
		}
		if (pos < s.length() && s.charAt(pos) == '+') {
			pos++;
			return unary();
		}
		return atom();
	}

	private double atom() {
		if (pos < s.length() && s.charAt(pos) == '(') {
			pos++;
			double v = sum();
			if (pos >= s.length() || s.charAt(pos) != ')') throw new IllegalArgumentException("missing )");
			pos++;
			return suffix(v);
		}
		int start = pos;
		while (pos < s.length() && (Character.isDigit(s.charAt(pos)) || s.charAt(pos) == '.')) pos++;
		if (start == pos) throw new IllegalArgumentException(pos < s.length() ? "didn't understand \"" + s.substring(pos) + "\"" : "it ends too soon");
		double v;
		try {
			v = Double.parseDouble(s.substring(start, pos));
		} catch (NumberFormatException e) {
			throw new IllegalArgumentException("\"" + s.substring(start, pos) + "\" isn't a number");
		}
		return suffix(v);
	}

	private double suffix(double v) {
		if (pos < s.length()) {
			char ch = s.charAt(pos);
			double m = ch == 'k' ? 1e3 : ch == 'm' ? 1e6 : ch == 'b' ? 1e9 : ch == 't' ? 1e12 : 1;
			if (m > 1) {
				pos++;
				return v * m;
			}
		}
		return v;
	}
}
