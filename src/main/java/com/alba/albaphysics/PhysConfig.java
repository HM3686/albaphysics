package com.alba.albaphysics;

import net.minecraftforge.common.ForgeConfigSpec;

public final class PhysConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.BooleanValue ITEMS_ENABLED;
    public static final ForgeConfigSpec.DoubleValue ITEM_TUMBLE;
    public static final ForgeConfigSpec.BooleanValue ITEM_PILES;
    public static final ForgeConfigSpec.BooleanValue CAPES_ENABLED;
    public static final ForgeConfigSpec.DoubleValue CAPE_WIND;
    public static final ForgeConfigSpec.DoubleValue CAPE_WATER;
    public static final ForgeConfigSpec.IntValue CAPE_SEGMENTS;
    public static final ForgeConfigSpec.IntValue CAPE_DISTANCE;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.comment("Items realistas").push("items");
        ITEMS_ENABLED = b.comment("Activa los items realistas al iniciar el juego").define("enabled", true);
        ITEM_TUMBLE = b.comment("Velocidad de giro de los items en el aire (1.0 = normal)")
                .defineInRange("tumbleSpeed", 1.0D, 0.2D, 3.0D);
        ITEM_PILES = b.comment("Los stacks se ven como montoncitos de varios items").define("piles", true);
        b.pop();

        b.comment("Capas con fisica de tela").push("capes");
        CAPES_ENABLED = b.comment("Activa la fisica de capas al iniciar el juego").define("enabled", true);
        CAPE_WIND = b.comment("Fuerza con la que el aire levanta y estira la capa (1.0 = normal)")
                .defineInRange("windStrength", 1.0D, 0.0D, 3.0D);
        CAPE_WATER = b.comment("Cuanto flota la capa dentro del agua (1.0 = normal)")
                .defineInRange("waterBuoyancy", 1.0D, 0.0D, 2.0D);
        CAPE_SEGMENTS = b.comment("Segmentos verticales de la capa (mas = mas detalle y mas costo)")
                .defineInRange("segments", 10, 6, 16);
        CAPE_DISTANCE = b.comment("Distancia maxima (bloques) a la que se simula la tela de otros jugadores")
                .defineInRange("simDistance", 48, 16, 96);
        b.pop();
        SPEC = b.build();
    }

    private PhysConfig() {}
}
