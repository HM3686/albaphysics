package com.alba.albaphysics;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.EntityType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.RenderingRegistry;

final class ClientInit {
    static void init() {
        // Reemplaza el renderer de items soltados (se instala despues de cargar todos los mods).
        RenderingRegistry.registerEntityRenderingHandler(EntityType.ITEM,
                manager -> new RealisticItemRenderer(manager, Minecraft.getInstance().getItemRenderer()));
        PhysHandler.registerKeys();
        MinecraftForge.EVENT_BUS.register(new PhysHandler());
        AlbaPhysics.LOGGER.info("Alba Physics: cliente listo");
    }

    private ClientInit() {}
}
