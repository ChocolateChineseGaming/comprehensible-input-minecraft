package com.plortinus.comprehensibleinput;

import java.util.Locale;

public enum Action {
	CHOPPING,
	MINE_STONE, MINE_COBBLESTONE, MINE_DEEPSLATE, MINE_OBSIDIAN,
	MINE_COAL, MINE_IRON, MINE_GOLD, MINE_COPPER, MINE_DIAMOND,
	MINE_REDSTONE, MINE_EMERALD, MINE_LAPIS, MINE_QUARTZ,
	DIG_DIRT, DIG_SAND, DIG_GRAVEL, DIG_CLAY, DIG_SNOW,
	EAT_APPLE, EAT_GOLDEN_APPLE, EAT_BREAD, EAT_CARROT, EAT_POTATO, EAT_BAKED_POTATO,
	EAT_BEEF, EAT_CHICKEN, EAT_MELON, EAT_BERRIES, EAT_FISH, EAT_COOKIE,
	DRINK_WATER, DRINK_MILK, DRINK_HONEY, DRINK_POTION,
	SWIM(10), SPRINT(20), CLIMB_LADDER(5), RIDE_HORSE(8), RIDE_CAMEL(8), RIDE_BOAT(8), RIDE_MINECART(8),
	WALK(30, true), CROUCH(6, true), JUMP(1, true),
	TIME_EARLY, TIME_MORNING, TIME_FORENOON, TIME_NOON,
	TIME_AFTERNOON, TIME_EVENING, TIME_NIGHT, WEATHER_DRY,
	WEATHER_RAIN, WEATHER_SNOW, WEATHER_STORM, HEALTH_FULL,
	HEALTH_PARTIAL, HEALTH_LOW, FOOD_FULL, FOOD_PARTIAL,
	FOOD_LOW, FOOD_EMPTY,
	CLOCK(true), LOOK(true), HOLD(true), HAVE(true), HOTBAR(true), PLACE(true), PICKUP(true), CRAFT(true), DROP(true),
	OPEN(true), OPEN_DOOR(true), CLOSE_DOOR(true), BREAK_BLOCK(true), EAT(true), FINISH_EATING(true), DRINK(true),
	CLEAR_GRASS(true), PICK_FLOWER(true), HARVEST(true),
	PICKAXE_MINING(true), SHOVELING(true), CLIPPING(true), WEAR_HEAD(true), WEAR_ARMOR(true),
	STRIKE(true), ATTACK(true), GUARD(true), SHIELD_BLOCK(true), DRAW_BOW(true),
	LOAD_CROSSBOW(true), RAISE_TRIDENT(true), SPY(true), HORN(true), BRUSH(true),
	TILL(true), MAKE_PATH(true), STRIP_LOG(true), SHEAR_SHEEP(true), SHOOT_BOW(true), SHOOT_CROSSBOW(true);

	public final boolean generated;
	final int ticks;
	final boolean travel;

	Action() { this(false); }
	Action(boolean generated) { this.generated = generated; ticks = 2; travel = false; }
	Action(int travelTicks) { this(travelTicks, false); }
	Action(int travelTicks, boolean generated) { this.generated = generated; ticks = travelTicks; travel = true; }

	public boolean learnerMovement() { return travel && generated; }

	public boolean environment() {
		return switch (this) {
			case TIME_EARLY, TIME_MORNING, TIME_FORENOON, TIME_NOON,
					TIME_AFTERNOON, TIME_EVENING, TIME_NIGHT, WEATHER_DRY,
					WEATHER_RAIN, WEATHER_SNOW, WEATHER_STORM, HEALTH_FULL,
					HEALTH_PARTIAL, HEALTH_LOW, FOOD_FULL, FOOD_PARTIAL,
					FOOD_LOW, FOOD_EMPTY -> true;
			default -> false;
		};
	}

	public String key() { return name().toLowerCase(Locale.ROOT); }
}
