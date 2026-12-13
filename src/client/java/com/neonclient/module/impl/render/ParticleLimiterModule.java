package com.neonclient.module.impl.render;

import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;

/** Feature #44: Caps excessive explosion, potion, and totem particles during heavy PvP to prevent FPS drops. */
public class ParticleLimiterModule extends Module {
    public final NumberSetting maxPerSecond = addSetting(
            new NumberSetting("MaxPerSecond", "Maximum particles allowed per second for limited types", 60.0, 0.0, 400.0, 10.0)
    );
    public final BooleanSetting limitExplosions = addSetting(new BooleanSetting("Explosions", "Limit explosion & emitter particles", true));
    public final BooleanSetting limitPotions = addSetting(new BooleanSetting("Potions", "Limit potion swirl & effect particles", true));
    public final BooleanSetting limitTotem = addSetting(new BooleanSetting("Totem", "Limit totem pop burst particles", true));

    private long windowStartMs = 0L;
    private int countInWindow = 0;

    public ParticleLimiterModule() {
        super("ParticleLimiter", "Caps excessive explosion, potion, and totem particles for steady PvP FPS", Category.RENDER);
    }

    @Override
    protected void onDisable() {
        countInWindow = 0;
        windowStartMs = 0L;
    }

    public static boolean shouldDrop(int currentCount, int maxAllowed) {
        return currentCount >= Math.max(0, maxAllowed);
    }

    public boolean shouldDropParticle(ParticleEffect effect) {
        if (!isEnabled() || effect == null) return false;
        var type = effect.getType();
        boolean tracked = (limitExplosions.get() && (type == ParticleTypes.EXPLOSION || type == ParticleTypes.EXPLOSION_EMITTER))
                || (limitPotions.get() && (type == ParticleTypes.EFFECT || type == ParticleTypes.INSTANT_EFFECT || type == ParticleTypes.ENTITY_EFFECT))
                || (limitTotem.get() && type == ParticleTypes.TOTEM_OF_UNDYING);
        if (!tracked) return false;

        long now = System.currentTimeMillis();
        if (now - windowStartMs >= 1000L) {
            windowStartMs = now;
            countInWindow = 0;
        }
        if (shouldDrop(countInWindow, maxPerSecond.getInt())) {
            return true;
        }
        countInWindow++;
        return false;
    }
}
