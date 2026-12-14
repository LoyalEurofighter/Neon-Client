package dev.gooba.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
public interface TickSpeedAccess {
    float getSpeed();

    void setSpeed(float f);
}
