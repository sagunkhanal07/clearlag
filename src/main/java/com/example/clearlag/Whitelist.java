package com.example.clearlag;

import java.util.Collection;
import java.util.regex.Pattern;

/** Matches item ids against entries, where * stands for any text. */
final class Whitelist {
	private Whitelist() {}

	static String normalize(String entry) {
		String e = entry.trim().toLowerCase();
		return e.contains(":") ? e : "minecraft:" + e;
	}

	static boolean matches(String itemId, Collection<String> entries) {
		for (String entry : entries) {
			if (entry.indexOf('*') < 0) {
				if (entry.equals(itemId)) return true;
			} else if (itemId.matches(Pattern.quote(entry).replace("*", "\\E.*\\Q"))) {
				return true;
			}
		}
		return false;
	}
}
