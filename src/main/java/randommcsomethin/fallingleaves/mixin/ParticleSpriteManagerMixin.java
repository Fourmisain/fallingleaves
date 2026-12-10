package randommcsomethin.fallingleaves.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleResources;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import randommcsomethin.fallingleaves.init.Leaves;
import randommcsomethin.fallingleaves.particle.FallingLeafParticle;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static randommcsomethin.fallingleaves.FallingLeavesClient.MOD_ID;
import static randommcsomethin.fallingleaves.init.Leaves.FACTORIES;

@Environment(EnvType.CLIENT)
@Mixin(value = ParticleResources.class, priority = 1010) // after Fabric API
public abstract class ParticleSpriteManagerMixin {

    @Shadow @Final
    private static Map<ResourceKey<ParticleProvider<?>>, ParticleResources.MutableSpriteSet> SPRITE_SETS;

    @Shadow @Final
    private Map<ParticleType<?>, ParticleProvider<?>> providers;

    @SuppressWarnings("unchecked")
    @Inject(method = "<init>", at = @At("RETURN"))
    private void registerLeafFactories(CallbackInfo ci) {
        for (var entry : Leaves.LEAVES.entrySet()) {
            var type = entry.getKey();
            var id = entry.getValue();

            var particleFactory = (ParticleProvider<BlockParticleOption>) providers.get(type);

            if (particleFactory == null) {
                var key = ResourceKey.create(ClientRegistries.PARTICLE_PROVIDER, id);
                var spriteProvider = SimpleSpriteProviderInvoker.init();
                SPRITE_SETS.put(key, spriteProvider);
                particleFactory = new FallingLeafParticle.BlockStateFactory(spriteProvider);
            }

            FACTORIES.put(type, particleFactory);
        }
    }

    @ModifyExpressionValue(method = "loadParticleDescription", at = @At(value = "INVOKE", target = "Ljava/util/Map;containsKey(Ljava/lang/Object;)Z"))
    public boolean allowCustomSprites(boolean original, @Local(argsOnly = true) ResourceKey<ParticleProvider<?>> key) {
        // runs on worker thread
        var id = key.identifier();
        if (id.getNamespace().equals(MOD_ID) && id.getPath().startsWith("block/"))
            return true;

        return original;
    }

    @Inject(method = "reload", at = @At("HEAD"))
    public void clearCustomSpriteProviders(CallbackInfoReturnable<CompletableFuture<Void>> cir) {
        // runs on Render thread
        Leaves.CUSTOM_LEAVES.clear();
    }

    // may be replaced with ModifyExpressionValue + ModifyArgs to get ReloadResult.id() (which is a local class that can't be accesswidened)
    @WrapOperation(
        method = "lambda$reload$5", // last lambda inside reload, forEach(reloadResult -> ...)
        at = @At(
            // spriteSets.get(arg.id())
            value = "INVOKE",
            target = "Ljava/util/Map;get(Ljava/lang/Object;)Ljava/lang/Object;",
            ordinal = 0
        )
    )
    private static Object useCustomSpriteProvider(Map<Identifier, Object> instance, Object id, Operation<Object> operation) {
        // runs on Render thread
        Object spriteProvider = operation.call(instance, id);

        if (spriteProvider == null) {
            var customSpriteProvider = SimpleSpriteProviderInvoker.init();
            Leaves.CUSTOM_LEAVES.put((Identifier) id, customSpriteProvider);
            return customSpriteProvider;
        }

        return spriteProvider;
    }

}
