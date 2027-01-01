package com.example.clearlag;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ClearLagMod implements ModInitializer {
	static final Logger LOG = LoggerFactory.getLogger("ClearLag");
	private static final long SECOND = 1_000_000_000L;
	/** Ticks to wait after removal so the server lets go of the entities before measuring. */
	private static final int MEASURE_DELAY = 2;

	Config config = new Config();
	final Countdown countdown = new Countdown(config.intervalSeconds);

	private long lastTick;
	private long lastMessage;
	private long lastMeasure;
	private int unreportedStacks;
	private long unreportedItems;
	private int measureIn = -1;
	private long heapBefore;
	private boolean gcDisabled;
	/** The most recent clear that removed something. */
	RemovedItems lastRemoved = new RemovedItems();
	long lastRemovedAt;

	@Override
	public void onInitialize() {
		gcDisabled = ManagementFactory.getRuntimeMXBean().getInputArguments().contains("-XX:+DisableExplicitGC");
		ServerLifecycleEvents.SERVER_STARTING.register(server -> start());
		ServerTickEvents.END_SERVER_TICK.register(this::tick);
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) ->
				ClearLagCommands.register(this, dispatcher));
	}

	private void start() {
		try {
			config = Config.load();
		} catch (IOException e) {
			LOG.error("Using default settings. Your config file was left untouched.", e);
			config = new Config();
		}
		countdown.reset(config.intervalSeconds);
		lastTick = System.nanoTime();
		// Pretend the last message and measurement were long ago.
		lastMessage = lastMeasure = lastTick - Durations.MAX * SECOND;
		unreportedStacks = 0;
		unreportedItems = 0;
		measureIn = -1;
		lastRemoved = new RemovedItems();
	}

	private void tick(MinecraftServer server) {
		long now = System.nanoTime();
		long elapsed = now - lastTick;
		lastTick = now;

		if (measureIn >= 0 && measureIn-- == 0) reportMemory(server);
		if (!config.enabled) return;

		int event = countdown.advance(elapsed, config.warningSeconds);
		if (event == 0) {
			clear(server, false);
		} else if (event > 0 && config.warningsEnabled) {
			broadcast(server, config.warningMessage.replace("{time}", Durations.format(event)),
					ChatFormatting.YELLOW);
		}
	}

	/** Removes all non-whitelisted dropped items in loaded chunks and returns the stack count. */
	int clear(MinecraftServer server, boolean manual) {
		List<ItemEntity> doomed = new ArrayList<>();
		for (ServerLevel level : server.getAllLevels()) {
			for (Entity entity : level.getAllEntities()) {
				if (entity instanceof ItemEntity item && item.isAlive() && !isProtected(item)) {
					doomed.add(item);
				}
			}
		}
		if (doomed.isEmpty()) return 0;

		long now = System.nanoTime();
		boolean measure = config.memoryTracking && !gcDisabled && measureIn < 0
				&& (manual || now - lastMeasure >= config.memoryCooldownSeconds * SECOND);
		if (measure) heapBefore = usedHeap();

		int stacks = doomed.size();
		RemovedItems removed = new RemovedItems();
		for (ItemEntity item : doomed) {
			removed.add(BuiltInRegistries.ITEM.getKey(item.getItem().getItem()).toString(),
					item.getItem().getCount());
			unreportedItems += item.getItem().getCount();
			item.discard();
		}
		unreportedStacks += stacks;
		lastRemoved = removed;
		lastRemovedAt = now;
		LOG.info("Removed: {}", String.join(", ", removed.lines()));
		doomed.clear();

		if (measure) {
			lastMeasure = now;
			measureIn = MEASURE_DELAY;
		}
		// Short intervals are summed into one message so chat is not flooded.
		if (manual || now - lastMessage >= config.messageCooldownSeconds * SECOND) {
			lastMessage = now;
			broadcast(server, config.clearMessage
					.replace("{items}", Long.toString(unreportedItems))
					.replace("{stacks}", Integer.toString(unreportedStacks)), ChatFormatting.GREEN);
			if (config.memoryTracking && gcDisabled) {
				broadcast(server, "[ClearLag] Memory can't be measured: -XX:+DisableExplicitGC is set.",
						ChatFormatting.GRAY);
			}
			unreportedItems = 0;
			unreportedStacks = 0;
		}
		return stacks;
	}

	private boolean isProtected(ItemEntity item) {
		String id = BuiltInRegistries.ITEM.getKey(item.getItem().getItem()).toString();
		return Whitelist.matches(id, config.whitelist);
	}

	/** Forces a garbage collection, which briefly pauses the server. */
	private void reportMemory(MinecraftServer server) {
		System.gc();
		double freed = Math.max(0, heapBefore - usedHeap()) / (1024.0 * 1024.0);
		broadcast(server, String.format(Locale.ROOT, "[ClearLag] Heap memory freed: %.2f MB", freed),
				ChatFormatting.AQUA);
	}

	private static long usedHeap() {
		Runtime runtime = Runtime.getRuntime();
		return runtime.totalMemory() - runtime.freeMemory();
	}

	private static void broadcast(MinecraftServer server, String text, ChatFormatting color) {
		server.getPlayerList().broadcastSystemMessage(Component.literal(text).withStyle(color), false);
	}
}
