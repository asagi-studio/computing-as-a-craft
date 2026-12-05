package com.asagistudio.caac;

import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.menu.DeviceMenu;
import com.asagistudio.caac.network.payload.Payloads;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

@Mod(CaaC.MOD_ID)
public final class CaaC {
    public static final String MOD_ID = "caac";

    public CaaC(IEventBus bus) {
        ModBlocks.register(bus);
        ModItems.register(bus);
        DeviceMenu.register(bus);
        bus.addListener(Payloads::register);
    }
}
