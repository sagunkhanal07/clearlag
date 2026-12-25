package com.example.clearlag;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parses and prints times such as 45, 45s, 5m, 1h30m. */
final class Durations {
	static final int MIN = 1;
	static final int MAX = 24 * 60 * 60;
	private static final Pattern FORMAT = Pattern.compile("(?:(\\d{1,6})h)?(?:(\\d{1,6})m)?(?:(\\d{1,6})s?)?");

	private Durations() {}

	/** Returns seconds, or -1 if the text is invalid or outside 1 second to 24 hours. */
	static int parse(String text) {
		Matcher m = FORMAT.matcher(text.trim().toLowerCase());
		if (text.isBlank() || !m.matches()) return -1;
		long total = number(m.group(1)) * 3600 + number(m.group(2)) * 60 + number(m.group(3));
		return total >= MIN && total <= MAX ? (int) total : -1;
	}

	private static long number(String s) {
		return s == null ? 0 : Long.parseLong(s);
	}

	static String format(long seconds) {
		long h = seconds / 3600, m = seconds % 3600 / 60, s = seconds % 60;
		StringBuilder out = new StringBuilder();
		if (h > 0) out.append(h).append("h ");
		if (m > 0) out.append(m).append("m ");
		if (s > 0 || out.isEmpty()) out.append(s).append("s");
		return out.toString().trim();
	}
}
