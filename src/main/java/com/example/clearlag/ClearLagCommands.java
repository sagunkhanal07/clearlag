package com.example.clearlag;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.io.IOException;
import java.util.List;
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.permissions.PermissionLevel;

/** The /clearlag command tree. */
final class ClearLagCommands {
	private static final Identifier ADMIN = Identifier.fromNamespaceAndPath("clearlag", "command/admin");

	private ClearLagCommands() {}

	static void register(ClearLagMod mod, CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(literal("clearlag")
				.then(literal("time").executes(c -> reply(c, mod.config.enabled
						? "Next clear in " + Durations.format(mod.countdown.secondsLeft())
						: "Auto-clear is off.")))
				.then(literal("last").executes(c -> showLast(mod, c)))
				.then(admin("now").executes(c -> {
					int removed = mod.clear(c.getSource().getServer(), true);
					mod.countdown.reset(mod.config.intervalSeconds);
					return reply(c, "Cleared " + removed + " stacks.");
				}))
				.then(admin("settings").executes(c -> showSettings(mod, c)))
				.then(admin("reload").executes(c -> {
					try {
						mod.config = Config.load();
					} catch (IOException e) {
						return fail(c, e.getMessage());
					}
					mod.countdown.reset(mod.config.intervalSeconds);
					return reply(c, "Config reloaded.");
				}))
				.then(toggle(mod, "enabled", (config, value) -> config.enabled = value))
				.then(toggle(mod, "warnings", (config, value) -> config.warningsEnabled = value))
				.then(toggle(mod, "memory", (config, value) -> config.memoryTracking = value))
				.then(admin("interval").then(argument("time", StringArgument.word()).executes(c -> {
					int seconds = Durations.parse(StringArgument.getString(c, "time"));
					if (seconds < 0) return fail(c, "Use 1s to 24h, for example 30s, 5m or 1h30m.");
					mod.config.intervalSeconds = seconds;
					mod.countdown.reset(seconds);
					return save(mod, c, "Interval set to " + Durations.format(seconds));
				})))
				.then(cooldown(mod, "memorycooldown", (config, value) -> config.memoryCooldownSeconds = value))
				.then(cooldown(mod, "messagecooldown", (config, value) -> config.messageCooldownSeconds = value))
				.then(admin("warntimes")
						.then(literal("add").then(argument("time", StringArgument.word())
								.executes(c -> editWarning(mod, c, true))))
						.then(literal("remove").then(argument("time", StringArgument.word())
								.executes(c -> editWarning(mod, c, false)))))
				.then(admin("message")
						.then(literal("warning").then(argument("text", StringArgument.greedyString()).executes(c -> {
							mod.config.warningMessage = StringArgument.getString(c, "text");
							return save(mod, c, "Warning message updated.");
						})))
						.then(literal("clear").then(argument("text", StringArgument.greedyString()).executes(c -> {
							mod.config.clearMessage = StringArgument.getString(c, "text");
							return save(mod, c, "Clear message updated.");
						}))))
				.then(admin("whitelist")
						.then(literal("list").executes(c ->
								reply(c, "Whitelist: " + String.join(", ", mod.config.whitelist))))
						.then(literal("hand").executes(c -> addHeldItem(mod, c)))
						.then(literal("add").then(argument("item", StringArgument.greedyString())
								.executes(c -> addItem(mod, c))))
						.then(literal("remove").then(argument("item", StringArgument.greedyString())
								.executes(c -> {
									String entry = Whitelist.normalize(StringArgument.getString(c, "item"));
									if (!mod.config.whitelist.remove(entry)) return fail(c, entry + " is not listed.");
									return save(mod, c, "Removed " + entry);
								})))));
	}

	private static LiteralArgumentBuilder<CommandSourceStack> admin(String name) {
		// Fabric rejects a hand-written lambda here. Operators pass by default.
		return literal(name).requires(PermissionPredicates.require(ADMIN, PermissionLevel.GAMEMASTERS));
	}

	private static LiteralArgumentBuilder<CommandSourceStack> toggle(
			ClearLagMod mod, String name, BiConsumer<Config, Boolean> setter) {
		return admin(name)
				.then(literal("true").executes(c -> setToggle(mod, c, name, setter, true)))
				.then(literal("false").executes(c -> setToggle(mod, c, name, setter, false)));
	}

	private static int setToggle(ClearLagMod mod, CommandContext<CommandSourceStack> c, String name,
			BiConsumer<Config, Boolean> setter, boolean value) {
		setter.accept(mod.config, value);
		if (name.equals("enabled")) mod.countdown.reset(mod.config.intervalSeconds);
		return save(mod, c, name + " = " + value);
	}

	private static LiteralArgumentBuilder<CommandSourceStack> cooldown(
			ClearLagMod mod, String name, BiConsumer<Config, Integer> setter) {
		return admin(name).then(argument("seconds", StringArgument.word()).executes(c -> {
			String text = StringArgument.getString(c, "seconds");
			int value = text.matches("\\d{1,5}") ? Integer.parseInt(text) : -1;
			if (value < 0 || value > Durations.MAX) return fail(c, "Use a number from 0 to " + Durations.MAX + ".");
			setter.accept(mod.config, value);
			return save(mod, c, name + " = " + value + "s");
		}));
	}

	private static int editWarning(ClearLagMod mod, CommandContext<CommandSourceStack> c, boolean add) {
		int seconds = Durations.parse(StringArgument.getString(c, "time"));
		if (seconds < 0) return fail(c, "Use a time such as 10s or 1m.");
		if (add) mod.config.warningSeconds.add(seconds);
		else if (!mod.config.warningSeconds.remove(seconds)) return fail(c, "No warning at that time.");
		return save(mod, c, (add ? "Added" : "Removed") + " warning at " + Durations.format(seconds));
	}

	private static int addItem(ClearLagMod mod, CommandContext<CommandSourceStack> c) {
		String entry = Whitelist.normalize(StringArgument.getString(c, "item"));
		if (!entry.contains("*")) {
			Identifier id = Identifier.tryParse(entry);
			if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) return fail(c, "Unknown item: " + entry);
		}
		mod.config.whitelist.add(entry);
		return save(mod, c, "Protected " + entry);
	}

	private static int addHeldItem(ClearLagMod mod, CommandContext<CommandSourceStack> c)
			throws CommandSyntaxException {
		var stack = c.getSource().getPlayerOrException().getMainHandItem();
		if (stack.isEmpty()) return fail(c, "You are not holding anything.");
		String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
		mod.config.whitelist.add(id);
		return save(mod, c, "Protected " + id);
	}

	private static int showLast(ClearLagMod mod, CommandContext<CommandSourceStack> c) {
		if (mod.lastRemoved.isEmpty()) return reply(c, "Nothing has been removed since the world started.");
		List<String> lines = mod.lastRemoved.lines();
		long ago = (System.nanoTime() - mod.lastRemovedAt) / 1_000_000_000L;
		StringBuilder text = new StringBuilder("Removed " + Durations.format(ago) + " ago:");
		lines.stream().limit(15).forEach(line -> text.append('\n').append(line));
		if (lines.size() > 15) text.append("\n...and ").append(lines.size() - 15).append(" more (see latest.log)");
		return reply(c, text.toString());
	}

	private static int showSettings(ClearLagMod mod, CommandContext<CommandSourceStack> c) {
		Config s = mod.config;
		return reply(c, String.join("\n",
				"enabled: " + s.enabled,
				"interval: " + Durations.format(s.intervalSeconds),
				"warnings: " + s.warningsEnabled + " at " + s.warningSeconds + " seconds",
				"memory: " + s.memoryTracking,
				"memorycooldown: " + s.memoryCooldownSeconds + "s",
				"messagecooldown: " + s.messageCooldownSeconds + "s",
				"message warning: " + s.warningMessage,
				"message clear: " + s.clearMessage,
				"whitelist: " + String.join(", ", s.whitelist)));
	}

	private static int save(ClearLagMod mod, CommandContext<CommandSourceStack> c, String success) {
		try {
			mod.config.save();
		} catch (IOException e) {
			ClearLagMod.LOG.error("Could not save config", e);
			return fail(c, "Changed for now, but saving failed. Check the server log.");
		}
		return reply(c, success);
	}

	private static int reply(CommandContext<CommandSourceStack> c, String text) {
		c.getSource().sendSuccess(() -> Component.literal(text), false);
		return 1;
	}

	private static int fail(CommandContext<CommandSourceStack> c, String text) {
		c.getSource().sendFailure(Component.literal(text));
		return 0;
	}
}
