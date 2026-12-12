package github.kasuminova.stellarcore.mixin.botania;

import github.kasuminova.stellarcore.asm.InlineHead;
import github.kasuminova.stellarcore.common.config.StellarCoreConfig;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vazkii.botania.common.crafting.recipe.CosmeticRemoveRecipe;

@SuppressWarnings("MethodMayBeStatic")
@Mixin(CosmeticRemoveRecipe.class)
public class MixinCosmeticRemoveRecipe {

    @InlineHead
    @Inject(method = "matches", at = @At("HEAD"), cancellable = true)
    private void removeMatches(final InventoryCrafting var1, final World var2, final CallbackInfoReturnable<Boolean> cir) {
        if (!StellarCoreConfig.FEATURES.botania.disableCosmeticRecipe) {
            return;
        }
        cir.setReturnValue(false);
    }

    @InlineHead
    @Inject(method = "getCraftingResult", at = @At("HEAD"), cancellable = true)
    private void removeGetCraftingResult(final InventoryCrafting var1, final CallbackInfoReturnable<ItemStack> cir) {
        if (!StellarCoreConfig.FEATURES.botania.disableCosmeticRecipe) {
            return;
        }
        cir.setReturnValue(ItemStack.EMPTY);
    }

}
