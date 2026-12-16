package com.plortinus.comprehensibleinput.client.mixin;

import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.client.ObjectEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayerGameMode.class)
abstract class OpenMixin {
	@Unique private int previousMenu;
	@Unique private net.minecraft.world.level.block.state.BlockState beforeUseState;

	@Inject(method = "useItemOn", at = @At("HEAD"))
	private void beforeUse(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand,
			BlockHitResult hit, CallbackInfoReturnable<InteractionResult> result) {
		previousMenu = player.containerMenu.containerId;
		beforeUseState = level.getBlockState(hit.getBlockPos());
	}

	@Inject(method = "useItemOn", at = @At("RETURN"))
	private void afterUse(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand,
			BlockHitResult hit, CallbackInfoReturnable<InteractionResult> result) {
		if (player.isSpectator() || !result.getReturnValue().consumesAction()) return;
		var after = level.getBlockState(hit.getBlockPos());
		if (previousMenu == player.containerMenu.containerId) {
			if (!after.is(beforeUseState.getBlock())) return;
			var powered = net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED;
			Action action = null;
			var compost = net.minecraft.world.level.block.ComposterBlock.LEVEL;
			if (after.is(net.minecraft.world.level.block.Blocks.COMPOSTER)
					&& beforeUseState.getValue(compost) == 8 && after.getValue(compost) == 0) action = Action.TAKE_COMPOST;
			var age = net.minecraft.world.level.block.SweetBerryBushBlock.AGE;
			if (after.is(net.minecraft.world.level.block.Blocks.SWEET_BERRY_BUSH)
					&& beforeUseState.getValue(age) > 1 && after.getValue(age) == 1) action = Action.PICK_BERRIES;
			var berries = net.minecraft.world.level.block.state.properties.BlockStateProperties.BERRIES;
			if ((after.is(net.minecraft.world.level.block.Blocks.CAVE_VINES)
					|| after.is(net.minecraft.world.level.block.Blocks.CAVE_VINES_PLANT))
					&& beforeUseState.getValue(berries) && !after.getValue(berries)) action = Action.PICK_BERRIES;
			if (after.getBlock() instanceof net.minecraft.world.level.block.ButtonBlock
					&& !beforeUseState.getValue(powered) && after.getValue(powered)) action = Action.PRESS_BUTTON;
			if (after.is(net.minecraft.world.level.block.Blocks.LEVER)
					&& beforeUseState.getValue(powered) != after.getValue(powered)) action = Action.PULL_LEVER;
			var note = net.minecraft.world.level.block.NoteBlock.NOTE;
			if (after.is(net.minecraft.world.level.block.Blocks.NOTE_BLOCK)
					&& !beforeUseState.getValue(note).equals(after.getValue(note))) action = Action.TUNE_NOTE;
			if (action != null && action.fixed()) ObjectEvents.confirmed(player, action);
			else if (action != null) ObjectEvents.confirmed(player, ObjectEvents.block(action, after));
			return;
		}
		var event = ObjectEvents.block(Action.OPEN, level.getBlockState(hit.getBlockPos()));
		if (event == null) return;
		boolean shulker = event.object().endsWith("shulker_box");
		if (shulker ? player.containerMenu instanceof ShulkerBoxMenu : player.containerMenu instanceof ChestMenu) {
			ObjectEvents.confirmed(player, event);
		}
	}
}
