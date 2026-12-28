package github.kasuminova.stellarcore.mixin.ic2_energynet;

import github.kasuminova.stellarcore.asm.InlineHead;
import github.kasuminova.stellarcore.common.config.StellarCoreConfig;
import github.kasuminova.stellarcore.common.util.StellarEnvironment;
import github.kasuminova.stellarcore.mixin.util.IC2GridTransfer;
import github.kasuminova.stellarcore.mixin.util.IStellarEnergyCalculatorLeg;
import ic2.core.energy.grid.EnergyNetGlobal;
import ic2.core.energy.grid.EnergyNetLocal;
import ic2.core.energy.grid.Grid;
import ic2.core.energy.grid.IEnergyCalculator;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.util.Collection;

@SuppressWarnings({"SynchronizationOnLocalVariableOrMethodParameter", "unchecked"})
@Mixin(targets = "ic2.core.energy.grid.GridUpdater", remap = false)
public class MixinGridUpdater {

    @Shadow
    private boolean busy;

    @Shadow
    private boolean isChangeStep;

    @Shadow
    @Final
    private EnergyNetLocal enet;

    @Shadow
    private void clearBusy() {
        throw new AssertionError();
    }

    @Unique
    private static volatile MethodHandle stellar_core$EnergyNetGlobal$getCalculator = null;

    @Unique
    private static volatile MethodHandle stellar_core$EnergyNetLocal$hasGrids = null;

    @Unique
    private static volatile MethodHandle stellar_core$EnergyNetLocal$getGrids = null;

    /**
     * @author Kasumi_Nova
     * @reason Parallel Calculation
     */
    @InlineHead
    @Inject(method = "startTransferCalc", at = @At("HEAD"), cancellable = true)
    private void startTransferCalc(final CallbackInfo ci) {
        if (!StellarCoreConfig.PERFORMANCE.industrialCraft2.energyCalculatorLeg || !StellarEnvironment.shouldParallel()) {
            return;
        }
        final IEnergyCalculator energyCalculator = stellar_core$EnergyNetGlobal$getCalculator();
        if (!(energyCalculator instanceof IStellarEnergyCalculatorLeg)) {
            return;
        }
        ci.cancel();

        assert !this.busy;
        this.isChangeStep = false;
        if (!stellar_core$EnergyNetLocal$hasGrids(enet) || !energyCalculator.runSyncStep(this.enet)) {
            return;
        }

        this.busy = true;
        try {
            IC2GridTransfer.run(stellar_core$EnergyNetLocal$getGrids(enet),
                    (IStellarEnergyCalculatorLeg) energyCalculator, StellarEnvironment.getConcurrency());
        } finally {
            clearBusy();
        }
    }

    @Unique
    private static IEnergyCalculator stellar_core$EnergyNetGlobal$getCalculator() {
        if (stellar_core$EnergyNetGlobal$getCalculator == null) {
            synchronized (EnergyNetGlobal.class) {
                if (stellar_core$EnergyNetGlobal$getCalculator == null) {
                    try {
                        stellar_core$EnergyNetGlobal$getCalculator = MethodHandles.lookup().unreflect(Class.forName("ic2.core.energy.grid.EnergyNetGlobal").getDeclaredMethod("getCalculator"));
                    } catch (Throwable e) {
                        throw new RuntimeException(e);
                    }
                }
            }
        }
        try {
            return (IEnergyCalculator) stellar_core$EnergyNetGlobal$getCalculator.invoke();
        } catch (Throwable e) {
            throw new RuntimeException(e);
        }
    }

    @Unique
    private static boolean stellar_core$EnergyNetLocal$hasGrids(final EnergyNetLocal enet) {
        if (stellar_core$EnergyNetLocal$hasGrids == null) {
            synchronized (EnergyNetLocal.class) {
                if (stellar_core$EnergyNetLocal$hasGrids == null) {
                    try {
                        stellar_core$EnergyNetLocal$hasGrids = MethodHandles.lookup().unreflect(Class.forName("ic2.core.energy.grid.EnergyNetLocal").getDeclaredMethod("hasGrids"));
                    } catch (Throwable e) {
                        throw new RuntimeException(e);
                    }
                }
            }
        }
        try {
            return (boolean) stellar_core$EnergyNetLocal$hasGrids.invoke(enet);
        } catch (Throwable e) {
            throw new RuntimeException(e);
        }
    }

    @Unique
    private static Collection<Grid> stellar_core$EnergyNetLocal$getGrids(final EnergyNetLocal enet) {
        if (stellar_core$EnergyNetLocal$getGrids == null) {
            synchronized (EnergyNetLocal.class) {
                if (stellar_core$EnergyNetLocal$getGrids == null) {
                    try {
                        stellar_core$EnergyNetLocal$getGrids = MethodHandles.lookup().unreflect(Class.forName("ic2.core.energy.grid.EnergyNetLocal").getDeclaredMethod("getGrids"));
                    } catch (Throwable e) {
                        throw new RuntimeException(e);
                    }
                }
            }
        }
        try {
            return (Collection<Grid>) stellar_core$EnergyNetLocal$getGrids.invoke(enet);
        } catch (Throwable e) {
            throw new RuntimeException(e);
        }
    }

}
