package com.deadlyhunter.modkit.client;

import com.deadlyhunter.modkit.Modkit;
import com.deadlyhunter.modkit.command.ModkitCommand;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;

@EventBusSubscriber(modid = Modkit.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class ModkitClientCommands {

    private ModkitClientCommands() {}

    @SubscribeEvent
    public static void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        ModkitCommand.register(event.getDispatcher());
    }
}
