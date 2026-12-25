package com.example.clearlag;

import java.util.Collection;

/** Tracks time to the next clear and makes sure each warning fires only once. */
final class Countdown {
	private static final long SECOND = 1_000_000_000L;
	private int interval;
	private long remaining;
	private long lastShown;

	Countdown(int intervalSeconds) {
		reset(intervalSeconds);
	}

	void reset(int intervalSeconds) {
		interval = intervalSeconds;
		remaining = intervalSeconds * SECOND;
		lastShown = intervalSeconds;
	}

	long secondsLeft() {
		return Math.max(0, (remaining + SECOND - 1) / SECOND);
	}

	/**
	 * Advances the timer. Returns 0 when it is time to clear, a positive number
	 * when a warning for that many seconds is due, and -1 otherwise.
	 */
	int advance(long elapsedNanos, Collection<Integer> warnings) {
		// Cap each step so a paused or frozen server does not skip the warnings.
		remaining -= Math.min(Math.max(elapsedNanos, 0), SECOND);
		if (remaining <= 0) {
			reset(interval);
			return 0;
		}
		long now = secondsLeft();
		int due = -1;
		for (int w : warnings) {
			if (w >= now && w < lastShown && (due == -1 || w < due)) due = w;
		}
		lastShown = now;
		return due;
	}
}
