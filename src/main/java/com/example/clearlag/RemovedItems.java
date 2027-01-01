package com.example.clearlag;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** What one clear removed: item id and how many. */
final class RemovedItems {
	private final Map<String, Long> counts = new TreeMap<>();

	void add(String itemId, int count) {
		counts.merge(itemId, (long) count, Long::sum);
	}

	boolean isEmpty() {
		return counts.isEmpty();
	}

	/** One line per item type, largest amount first. */
	List<String> lines() {
		List<Map.Entry<String, Long>> entries = new ArrayList<>(counts.entrySet());
		entries.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
		List<String> lines = new ArrayList<>();
		for (Map.Entry<String, Long> entry : entries) {
			lines.add(entry.getValue() + " x " + entry.getKey().replace("minecraft:", ""));
		}
		return lines;
	}
}
