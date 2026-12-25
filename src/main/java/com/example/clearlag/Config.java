package com.example.clearlag;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.TreeSet;
import net.fabricmc.loader.api.FabricLoader;

final class Config {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("clearlag.json");

	boolean enabled = true;
	int intervalSeconds = 300;
	boolean warningsEnabled = true;
	TreeSet<Integer> warningSeconds = new TreeSet<>(List.of(60, 30, 10, 5, 3, 2, 1));
	String warningMessage = "[ClearLag] Dropped items will be removed in {time}!";
	String clearMessage = "[ClearLag] Removed {items} items ({stacks} stacks).";
	boolean memoryTracking = true;
	int memoryCooldownSeconds = 30;
	int messageCooldownSeconds = 10;
	TreeSet<String> whitelist = new TreeSet<>(List.of(
			"minecraft:netherite_*",
			"minecraft:ancient_debris",
			"minecraft:elytra",
			"minecraft:totem_of_undying",
			"minecraft:*shulker_box"));

	static Config load() throws IOException {
		if (!Files.exists(FILE)) {
			Config fresh = new Config();
			fresh.save();
			return fresh;
		}
		try {
			Config c = GSON.fromJson(Files.readString(FILE), Config.class);
			Objects.requireNonNull(c, "file is empty");
			c.validate();
			return c;
		} catch (RuntimeException e) {
			throw new IOException("Invalid " + FILE + ": " + e.getMessage(), e);
		}
	}

	private void validate() {
		intervalSeconds = Math.clamp(intervalSeconds, Durations.MIN, Durations.MAX);
		memoryCooldownSeconds = Math.clamp(memoryCooldownSeconds, 0, Durations.MAX);
		messageCooldownSeconds = Math.clamp(messageCooldownSeconds, 0, Durations.MAX);
		Objects.requireNonNull(warningMessage, "warningMessage");
		Objects.requireNonNull(clearMessage, "clearMessage");
		warningSeconds.removeIf(w -> w == null || w < 1 || w > Durations.MAX);
		List<String> entries = new ArrayList<>(whitelist);
		whitelist.clear();
		for (String entry : entries) whitelist.add(Whitelist.normalize(entry));
	}

	void save() throws IOException {
		Files.createDirectories(FILE.getParent());
		Files.writeString(FILE, GSON.toJson(this));
	}
}
