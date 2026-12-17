package com.alba.albaphysics;

/** Estado compartido del cliente. */
final class PhysState {
    static Boolean itemsOverride;
    static Boolean capesOverride;
    /** true solo mientras se dibuja el mundo (no la vista previa del inventario). */
    static boolean inWorldPass;

    static boolean itemsEnabled() {
        return itemsOverride != null ? itemsOverride : PhysConfig.ITEMS_ENABLED.get();
    }

    static boolean capesEnabled() {
        return capesOverride != null ? capesOverride : PhysConfig.CAPES_ENABLED.get();
    }

    private PhysState() {}
}
