package com.plortinus.comprehensibleinput.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.ActionLog;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

import static com.plortinus.comprehensibleinput.Action.*;
import static com.plortinus.comprehensibleinput.LearningLevel.*;

/** Drive real attacks in a disposable survival world, independently of any installed voice. */
public final class WeaponGameTest implements FabricClientGameTest {
	private SurvivalSession game;
	private long since;

	@Override public void runTest(ClientGameTestContext context) {
		try (var world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksDownload();
			try (var session = new SurvivalSession(context, world.getServer()::runCommand)) {
				game = session;
				int volume = context.computeOnClient(c -> game.mod.learning.voiceVolume());
				context.runOnClient(c -> game.mod.setVoiceVolume(0));
				try {
					game.run("gamerule minecraft:spawn_mobs false");
					game.run("gamerule minecraft:mob_drops false");
					game.run("difficulty normal");
					game.run("time set midnight");
					game.run("fill -5 169 0 5 169 24 grass_block");
					game.run("tp @p 0.5 170 0.5 0 0");
					game.held("wooden_spear");
					jabs();
					charge();
					projectiles();
				} finally {
					context.runOnClient(c -> game.mod.setVoiceVolume(volume));
				}
			}
		}
	}

	private void mark() {
		since = game.context.computeOnClient(c -> game.mod.history.find(ActionLog.Filter.ALL, "").stream()
				.findFirst().map(ActionLog.Entry::id).orElse(0L));
	}

	private List<ActionLog.Entry> events(Action action) {
		return game.context.computeOnClient(c -> game.mod.history.find(ActionLog.Filter.ALL, "").stream()
				.filter(e -> e.id() > since && e.card().sentence().action() == action).toList());
	}

	private void none(Action... actions) {
		for (Action a : actions) if (!events(a).isEmpty()) throw new AssertionError("Unexpected " + events(a));
	}

	private ActionLog.Entry one(Action action, String beginner, String intermediate) {
		var matches = events(action);
		if (matches.size() != 1) throw new AssertionError("Expected one " + action + ", got " + matches);
		var e = matches.getFirst();
		if (!game.mod.narration.describe(e.observation(), BEGINNER).chinese().equals(beginner)
				|| !game.mod.narration.describe(e.observation(), INTERMEDIATE).chinese().equals(intermediate)
				|| !game.mod.narration.describe(e.observation(), e.level()).equals(e.card().sentence()))
			throw new AssertionError("Wrong action or stale observation " + e);
		return e;
	}

	private void jab() {
		game.context.waitTicks(38); // Let the actual weapon cool down.
		mark();
		var input = game.context.getInput();
		input.holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
		try { game.context.waitTicks(1); }
		finally { input.releaseMouse(InputConstants.MOUSE_BUTTON_LEFT); }
		game.context.waitTicks(7);
		one(SPEAR_JAB, "我刺了一下。", "我用矛刺了一下。");
		none(HIT_TARGET, ATTACK, STRIKE);
	}

	private void jabs() {
		jab();
		none(SPEAR_HIT);
		game.run("summon zombie 0.5 170 3.5 {NoAI:1b,Invulnerable:1b}");
		jab();
		none(SPEAR_HIT);
		game.run("kill @e[type=zombie]");
		game.run("summon zombie 0.5 170 3.4 {NoAI:1b}");
		game.run("summon skeleton 0.5 170 4.65 {NoAI:1b}");
		jab();
		var hits = events(SPEAR_HIT);
		if (hits.size() != 2 || !hits.stream().map(e -> e.card().sentence().chinese()).toList()
				.containsAll(List.of("我刺中了僵尸。", "我刺中了骷髅。"))
				|| hits.stream().filter(e -> e.status() == ActionLog.Status.SHOWN).count() != 1
				|| events(SPEAR_JAB).getFirst().status() != ActionLog.Status.QUIET)
			throw new AssertionError("A multi-target thrust should show only one hit " + hits);
		game.run("kill @e[type=zombie]");
		game.run("kill @e[type=skeleton]");
		game.run("summon zombie 0.5 170 4.1 {NoAI:1b,Health:0.1f}");
		jab();
		one(SPEAR_HIT, "我刺中了僵尸。", "我用矛刺中了僵尸。");
		if (events(DEFEAT).size() != 1 || events(DEFEAT).getFirst().status() != ActionLog.Status.QUIET)
			throw new AssertionError("Lethal hit lost or repeated " + events(DEFEAT));
	}

	private void charge() {
		var ctx = game.context;
		ctx.runOnClient(c -> game.mod.selectLevel(INTERMEDIATE));
		game.held("iron_spear");
		game.run("summon zombie 0.5 170 10.1 {NoAI:1b}");
		ctx.waitTicks(22);
		mark();
		ctx.getInput().holdMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		try {
			ctx.waitTicks(20);
			one(RAISE_SPEAR, "我举着矛。", "我正举着矛。");
			none(SPEAR_HIT, HIT_TARGET, SPEAR_JAB);
			ctx.runOnClient(c -> {
				c.options.keyUp.setDown(true);
				c.options.keySprint.setDown(true);
			});
			ctx.waitFor(c -> game.mod.history.find(ActionLog.Filter.ALL, "").stream()
					.anyMatch(e -> e.id() > since && e.card().sentence().action() == SPEAR_HIT), 50);
		} finally {
			ctx.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_RIGHT);
			ctx.runOnClient(c -> {
				c.options.keyUp.setDown(false);
				c.options.keySprint.setDown(false);
			});
		}
		ctx.waitTicks(8);
		none(SPEAR_JAB, HIT_TARGET);
		one(SPEAR_HIT, "我刺中了僵尸。", "我用矛刺中了僵尸。");
		game.run("kill @e[type=zombie]");
		game.run("tp @p 0.5 170 0.5 0 -35");
	}

	private void use(int ticks) {
		var ctx = game.context;
		mark();
		ctx.getInput().holdMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		try { ctx.waitTicks(ticks); }
		finally { ctx.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_RIGHT); }
		ctx.waitTicks(9);
	}

	private void projectiles() {
		game.held("trident");
		use(3);
		none(THROW_TRIDENT, SPEAR_HIT);
		use(16);
		one(THROW_TRIDENT, "我扔出了三叉戟。", "我把三叉戟扔出去了。");
		for (String ammo : List.of("arrow", "firework_rocket")) {
			game.held("crossbow[charged_projectiles=[{id:'minecraft:" + ammo + "',count:1}]]");
			use(2);
			if (ammo.equals("arrow")) {
				one(SHOOT_CROSSBOW, "我射了一箭。", "我用弩射出了一支箭。");
				none(CROSSBOW_FIREWORK);
			} else {
				one(CROSSBOW_FIREWORK, "我发射了烟花。", "我用弩发射了烟花。");
				none(SHOOT_CROSSBOW, LAUNCH_FIREWORK);
			}
			var round = "{id:'minecraft:" + ammo + "',count:1}";
			game.held("crossbow[charged_projectiles=[" + String.join(",", round, round, round) + "]]");
			use(2);
			if (ammo.equals("arrow")) {
				one(SHOOT_CROSSBOW, "我射了几支箭。", "我用弩射出了几支箭。");
				none(CROSSBOW_FIREWORK);
			} else {
				one(CROSSBOW_FIREWORK, "我放了些烟花。", "我用弩发射了些烟花。");
				none(SHOOT_CROSSBOW, LAUNCH_FIREWORK);
			}
		}
	}
}
