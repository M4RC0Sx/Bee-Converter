package io.github.m4rc0sx.beeconverter.menu;

import io.github.m4rc0sx.beeconverter.blockentity.EncagerBlockEntity;
import io.github.m4rc0sx.beeconverter.registry.ModBlocks;
import io.github.m4rc0sx.beeconverter.registry.ModMenus;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.SimpleContainerData;

public class EncagerMenu extends MachineMenu {
  /** Client-side constructor: the block entity is the client copy at the synced position. */
  public EncagerMenu(int containerId, Inventory playerInventory, FriendlyByteBuf buffer) {
    super(
        ModMenus.ENCAGER.get(),
        containerId,
        playerInventory,
        clientMachine(playerInventory, buffer.readBlockPos(), EncagerBlockEntity.class),
        new SimpleContainerData(DATA_COUNT),
        ModBlocks.BEE_ENCAGER.get());
  }

  /** Server-side constructor. */
  public EncagerMenu(int containerId, Inventory playerInventory, EncagerBlockEntity machine) {
    super(
        ModMenus.ENCAGER.get(),
        containerId,
        playerInventory,
        machine,
        machine.dataAccess,
        ModBlocks.BEE_ENCAGER.get());
  }
}
