package io.github.m4rc0sx.beeconverter.gametest;

import cy.jdkdigital.productivebees.common.item.BeeCage;
import cy.jdkdigital.productivebees.init.ModItems;
import cy.jdkdigital.productivelib.event.UpgradeTooltipEvent;
import io.github.m4rc0sx.beeconverter.blockentity.MachineBlockEntity;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.bee.Bee;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/** Helpers shared by the machine GameTests. */
final class GameTestSupport {
  static final BlockPos POS = new BlockPos(2, 1, 2);
  static final int FULL_ENERGY = 10_000;
  static final int DEFAULT_TIMEOUT = 100;

  private GameTestSupport() {}

  /** Places {@code block} at {@link #POS} and returns its block entity. */
  static <T extends MachineBlockEntity<?>> T place(
      GameTestHelper helper, Block block, Class<T> type) {
    helper.setBlock(POS, block);
    return helper.getBlockEntity(POS, type);
  }

  /** Charges the machine the way a cable would. */
  static void charge(MachineBlockEntity<?> machine, int amount) {
    try (var transaction = Transaction.openRoot()) {
      machine.getEnergy().insert(amount, transaction);
      transaction.commit();
    }
  }

  static ItemStack slot(MachineBlockEntity<?> machine, int slot) {
    return machine.getInventory().getStack(slot);
  }

  /** How much of {@code stack} the handler would take into {@code slot}; nothing is changed. */
  static int simulateInsert(ResourceHandler<ItemResource> handler, int slot, ItemStack stack) {
    try (var transaction = Transaction.openRoot()) {
      return handler.insert(slot, ItemResource.of(stack), stack.getCount(), transaction);
    }
  }

  /** How many items the handler would give from {@code slot}; nothing is changed. */
  static int simulateExtract(ResourceHandler<ItemResource> handler, int slot) {
    ItemResource resource = handler.getResource(slot);
    if (resource.isEmpty()) {
      return 0;
    }
    try (var transaction = Transaction.openRoot()) {
      return handler.extract(slot, resource, handler.getAmountAsInt(slot), transaction);
    }
  }

  /** A bee cage holding a vanilla bee, as produced by Productive Bees when capturing one. */
  static ItemStack beeCage(GameTestHelper helper) {
    Bee bee = EntityType.BEE.create(helper.getLevel(), EntitySpawnReason.NATURAL);
    ItemStack cage = new ItemStack(ModItems.BEE_CAGE.get());
    BeeCage.captureEntity(bee, cage);
    return cage;
  }

  /** Translation keys of the "Valid blocks" lines ProductiveLib collects for an upgrade. */
  static List<String> tooltipKeys(Item upgrade) {
    var event =
        new UpgradeTooltipEvent(
            new ItemStack(upgrade), Item.TooltipContext.EMPTY, line -> {}, null);
    NeoForge.EVENT_BUS.post(event);
    return event.getValidBlocks().stream()
        .map(UpgradeTooltipEvent.TooltipComponent::translationKey)
        .toList();
  }
}
