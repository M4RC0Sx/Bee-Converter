package io.github.m4rc0sx.beeconverter.menu;

import io.github.m4rc0sx.beeconverter.blockentity.ConverterBlockEntity;
import io.github.m4rc0sx.beeconverter.registry.ModBlocks;
import io.github.m4rc0sx.beeconverter.registry.ModMenus;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.SimpleContainerData;

public class ConverterMenu extends MachineMenu {
  /** Client-side constructor: the block entity is the client copy at the synced position. */
  public ConverterMenu(int containerId, Inventory playerInventory, FriendlyByteBuf buffer) {
    super(
        ModMenus.CONVERTER.get(),
        containerId,
        playerInventory,
        clientMachine(playerInventory, buffer.readBlockPos(), ConverterBlockEntity.class),
        new SimpleContainerData(DATA_COUNT),
        ModBlocks.BEE_CONVERTER.get());
  }

  /** Server-side constructor. */
  public ConverterMenu(int containerId, Inventory playerInventory, ConverterBlockEntity machine) {
    super(
        ModMenus.CONVERTER.get(),
        containerId,
        playerInventory,
        machine,
        machine.dataAccess,
        ModBlocks.BEE_CONVERTER.get());
  }
}
