package io.github.m4rc0sx.beeconverter.client;

import io.github.m4rc0sx.beeconverter.BeeConverter;
import io.github.m4rc0sx.beeconverter.menu.ConverterMenu;
import io.github.m4rc0sx.beeconverter.menu.EncagerMenu;
import io.github.m4rc0sx.beeconverter.registry.ModMenus;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = BeeConverter.MOD_ID, value = Dist.CLIENT)
public final class ClientSetup {
  private static final MachineScreen.Style CONVERTER =
      new MachineScreen.Style(
          "bee_converter", "gui.beeconverter.progress", "gui.beeconverter.attempt_time");
  private static final MachineScreen.Style ENCAGER =
      new MachineScreen.Style(
          "bee_encager", "gui.beeconverter.encager_progress", "gui.beeconverter.encager_time");

  private ClientSetup() {}

  @SubscribeEvent
  public static void registerScreens(RegisterMenuScreensEvent event) {
    event.register(
        ModMenus.CONVERTER.get(),
        (ConverterMenu menu, Inventory inventory, Component title) ->
            new MachineScreen<>(menu, inventory, title, CONVERTER));
    event.register(
        ModMenus.ENCAGER.get(),
        (EncagerMenu menu, Inventory inventory, Component title) ->
            new MachineScreen<>(menu, inventory, title, ENCAGER));
  }
}
