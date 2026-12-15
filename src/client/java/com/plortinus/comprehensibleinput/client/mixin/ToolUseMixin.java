package com.plortinus.comprehensibleinput.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.client.ObjectEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ItemStack.class)
abstract class ToolUseMixin {
	@WrapMethod(method = "useOn")
	private InteractionResult observeTool(UseOnContext context, Operation<InteractionResult> original) {
		if (!(context.getPlayer() instanceof ServerPlayer player)) return original.call(context);
		var before = context.getClickedBlockState();
		var tool = context.getItemInHand().copyWithCount(1);
		var result = original.call(context);
		if (!result.consumesAction()) return result;
		var after = context.getLevel().getBlockState(context.getClickedPos());
		if (before.is(after.getBlock())) return result;
		var key = BuiltInRegistries.BLOCK.getKey(before.getBlock());
		var next = BuiltInRegistries.BLOCK.getKey(after.getBlock());
		Action action = null;
		if (after.is(Blocks.FARMLAND)) action = Action.TILL;
		else if (after.is(Blocks.DIRT_PATH)) action = Action.MAKE_PATH;
		else if (key.getNamespace().equals("minecraft") && next.getNamespace().equals("minecraft")
				&& (key.getPath().endsWith("_log") || key.getPath().endsWith("_wood"))
				&& next.getPath().equals("stripped_" + key.getPath())) action = Action.STRIP_LOG;
		if (action != null) ObjectEvents.confirmed(player, ObjectEvents.item(action, tool, 1));
		return result;
	}
}
