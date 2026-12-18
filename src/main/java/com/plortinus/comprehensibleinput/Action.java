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
	SWIM(10), DIVE(10, true), SPRINT(20), CLIMB_LADDER(5), RIDE_HORSE(8), RIDE_CAMEL(8), RIDE_BOAT(8), RIDE_MINECART(8),
	WALK(30, true), CROUCH(6, true), JUMP(1, true),
	ROW_BOAT(8, true), BOARD_BOAT(true), LEAVE_BOAT(true), MOUNT_HORSE(true), DISMOUNT_HORSE(true),
	MOUNT_CAMEL(true), DISMOUNT_CAMEL(true), SIT_DOWN(true),
	HURT(true), DEATH(true), RESPAWN(true), WAKE_UP(true),
	TIME_EARLY, TIME_MORNING, TIME_FORENOON, TIME_NOON,
	TIME_AFTERNOON, TIME_EVENING, TIME_NIGHT, WEATHER_DRY,
	WEATHER_RAIN, WEATHER_SNOW, WEATHER_STORM, HEALTH_FULL,
	HEALTH_PARTIAL, HEALTH_LOW, FOOD_FULL, FOOD_PARTIAL,
	FOOD_LOW, FOOD_EMPTY,
	RING_BELL(true), PRESS_BUTTON(true), PULL_LEVER(true), TUNE_NOTE(true),
	CLOCK(true), LOOK(true), HOLD(true), HAVE(true), HOTBAR(true), PLACE(true), PICKUP(true), CRAFT(true), DROP(true),
	OPEN(true), OPEN_DOOR(true), CLOSE_DOOR(true), BREAK_BLOCK(true), EAT(true), FINISH_EATING(true), DRINK(true),
	CLEAR_GRASS(true), PICK_FLOWER(true), HARVEST(true),
	PICKAXE_MINING(true), SHOVELING(true), CLIPPING(true), WEAR_HEAD(true), WEAR_ARMOR(true),
	STRIKE(true), ATTACK(true), GUARD(true), SHIELD_BLOCK(true), DRAW_BOW(true),
	LOAD_CROSSBOW(true), RAISE_TRIDENT(true), RAISE_SPEAR(true), SPY(true), HORN(true), BRUSH(true),
	SPEAR_JAB(Kind.RESULT), SPEAR_HIT(Kind.RESULT), THROW_TRIDENT(Kind.RESULT), CROSSBOW_FIREWORK(Kind.RESULT),
	TILL(true), MAKE_PATH(true), STRIP_LOG(true), SHEAR_SHEEP(true), SHOOT_BOW(true), SHOOT_CROSSBOW(true),
	OPEN_INVENTORY(Kind.OPEN), CLOSE_INVENTORY(Kind.SOFT), OPEN_CRAFTING_TABLE(Kind.OPEN),
	OPEN_FURNACE(Kind.OPEN), OPEN_BLAST_FURNACE(Kind.OPEN), OPEN_SMOKER(Kind.OPEN),
	OPEN_BREWING_STAND(Kind.OPEN), OPEN_HOPPER(Kind.OPEN), OPEN_DISPENSER(Kind.OPEN), OPEN_DROPPER(Kind.OPEN),
	OPEN_GRINDSTONE(Kind.OPEN), OPEN_CARTOGRAPHY_TABLE(Kind.OPEN), READ_LECTERN(Kind.OPEN), OPEN_BOOK(Kind.OPEN),
	OPEN_RECIPE_BOOK(Kind.MENU), TRADE_MENU(Kind.OPEN), TRADE(Kind.MENU), ADD_FUEL(Kind.MENU),
	REMOVE_HELMET(Kind.MENU), REMOVE_CHESTPLATE(Kind.MENU), REMOVE_LEGGINGS(Kind.MENU), REMOVE_BOOTS(Kind.MENU),
	SWAP_HANDS(Kind.RESULT), SWAP_BOTH(Kind.RESULT), SLEEP_BED(Kind.REST), SLEEP_STRAW(Kind.REST),
	ENTER_WATER(Kind.SOFT), LEAVE_WATER(Kind.SOFT), SURFACE(Kind.SOFT), GAIN_LEVEL(Kind.SOFT),
	GAIN_XP(Kind.SOFT), OUT_OF_AIR(Kind.SOFT), ON_FIRE(Kind.SOFT), FINISH_WATER(Kind.RESULT),
	FINISH_MILK(Kind.RESULT), FINISH_HONEY(Kind.RESULT), FINISH_POTION(Kind.RESULT), EAT_CAKE(Kind.RESULT),
	FILL_WATER(Kind.RESULT), FILL_LAVA(Kind.RESULT), POUR_WATER(Kind.RESULT), POUR_LAVA(Kind.RESULT),
	SCOOP_SNOW(Kind.RESULT), FERTILIZE(Kind.RESULT), MILK(Kind.RESULT), BREED(Kind.RESULT),
	CAST_LINE(Kind.RESULT), REEL_IN(Kind.RESULT), CATCH_FISH(Kind.RESULT), POT_FLOWER(Kind.RESULT), UNPOT_FLOWER(Kind.RESULT),
	PLACE_BOAT(Kind.RESULT), PLACE_RAFT(Kind.RESULT), PLACE_MINECART(Kind.RESULT), HANG_PAINTING(Kind.RESULT),
	TOOL_BROKE(Kind.RESULT),
	HIT_TARGET(Kind.SOFT), ENCHANT(Kind.MENU), PLAY_NOTE(Kind.RESULT), START_RECORD(Kind.RESULT),
	THROW_EGG(Kind.RESULT), THROW_SNOWBALL(Kind.RESULT), THROW_PEARL(Kind.RESULT), THROW_POTION(Kind.RESULT),
	MAKE_MAP(Kind.RESULT), DOWN_LADDER(6, true), CLIMB_VINE(6, true), CLIMB_SCAFFOLD(6, true), WADE(16, true),
	GLIDE(6, true), TALK_VILLAGER(Kind.OPEN), FILL_CAULDRON(Kind.RESULT), WASH_ARMOR(Kind.RESULT),
	WASH_BANNER(Kind.RESULT), CUT_STONE(Kind.MENU), PICK_BERRIES(Kind.RESULT), STORE(true), TAKE_OUT(true),
	CLOSE_STORAGE(true), COLLECT_OUTPUT(true), OFFHAND(true), FEED(true), DEFEAT(true), FINISH_DIG(true),
	FINISH_REMOVE(true), PUT_HOPPER(true), TAKE_HOPPER(true),
	ADD_CAMPFIRE(Kind.RESULT), ADD_COMPOST(Kind.RESULT), TAKE_COMPOST(Kind.RESULT), SET_SPAWN(Kind.RESULT),
	START_SMELTING(Kind.MENU), MOUNT_INVENTORY(Kind.OPEN), RIDE_RAFT(8, true), ROW_RAFT(8, true),
	RIDE_DONKEY(8, true), RIDE_MULE(8, true), RIDE_PIG(8, true), RIDE_GHAST(8, true), RIDE_NAUTILUS(8, true),
	RIDE_ZOMBIE_NAUTILUS(8, true), RIDE_SKELETON_HORSE(8, true), RIDE_ZOMBIE_HORSE(8, true),
	RIDE_STRIDER(8, true), ENTER_NETHER(Kind.RESULT), ENTER_OVERWORLD(Kind.RESULT), ENTER_END(Kind.RESULT),
	THROW_EXPERIENCE(Kind.RESULT), THROW_WIND(Kind.RESULT), LAUNCH_FIREWORK(Kind.RESULT), THROW_EYE(Kind.RESULT),
	TAME(true), PLACE_CUSHION(true), RELEASE_FISH(true);

	private enum Kind { OPEN, MENU, RESULT, SOFT, REST }
	private final Kind kind;
	public final boolean generated;
	final int ticks;
	final boolean travel;

	Action() { this(false); }
	Action(boolean generated) { this.generated = generated; ticks = 2; travel = false; kind = null; }
	Action(Kind kind) { this.kind = kind; generated = true; ticks = 1; travel = false; }
	Action(int travelTicks) { this(travelTicks, false); }
	Action(int travelTicks, boolean generated) { this.generated = generated; ticks = travelTicks; travel = true; kind = null; }

	public boolean fixed() { return kind != null; }
	/** Names, inventory queries and old exact times have no dedicated recordings. */
	public boolean onDemandSpeech() {
		return this == HOTBAR || this == LOOK || this == HOLD || this == HAVE || this == CLOCK;
	}
	public boolean sleeping() { return kind == Kind.REST; }
	public boolean opening() { return kind == Kind.OPEN || this == OPEN; }
	public boolean incidental() { return kind == Kind.SOFT || this == CLOSE_STORAGE || this == START_SMELTING; }
	public boolean transfer() {
		return switch (this) {
			case STORE, TAKE_OUT, PUT_HOPPER, TAKE_HOPPER, COLLECT_OUTPUT -> true;
			default -> false;
		};
	}

	public boolean inMenu() {
		return opening() || transfer() || kind == Kind.MENU || this == CRAFT || this == OFFHAND || this == DROP;
	}

	public boolean finishedBlock() { return this == FINISH_DIG || this == FINISH_REMOVE; }

	public boolean melee() { return this == ATTACK || this == STRIKE || this == SPEAR_JAB || this == SPEAR_HIT; }

	public boolean finishedDrink() {
		return this == FINISH_WATER || this == FINISH_MILK || this == FINISH_HONEY || this == FINISH_POTION;
	}

	public boolean learnerMovement() { return travel && generated; }

	public boolean vehicleChange() {
		return switch (this) {
			case BOARD_BOAT, LEAVE_BOAT, MOUNT_HORSE, DISMOUNT_HORSE, MOUNT_CAMEL, DISMOUNT_CAMEL, SIT_DOWN -> true;
			default -> false;
		};
	}

	public boolean vehicleRelated() {
		return vehicleChange() || switch (this) {
			case ROW_BOAT, RIDE_BOAT, RIDE_CAMEL, RIDE_HORSE, RIDE_MINECART,
					RIDE_RAFT, ROW_RAFT, RIDE_DONKEY, RIDE_MULE, RIDE_PIG, RIDE_GHAST, RIDE_NAUTILUS,
					RIDE_ZOMBIE_NAUTILUS, RIDE_SKELETON_HORSE, RIDE_ZOMBIE_HORSE, RIDE_STRIDER -> true;
			default -> false;
		};
	}

	public boolean equipping() { return this == WEAR_HEAD || this == WEAR_ARMOR; }

	public boolean breakingBlock() {
		return this == BREAK_BLOCK || this == PICKAXE_MINING || this == SHOVELING || this == CLIPPING;
	}

	public boolean playerState() {
		return this == HURT || this == DEATH || this == RESPAWN || this == WAKE_UP;
	}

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
