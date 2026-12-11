package io.github.m4rc0sx.beeconverter.compat;

import cy.jdkdigital.productivelib.event.UpgradeTooltipEvent;
import cy.jdkdigital.productivelib.registry.LibItems;
import io.github.m4rc0sx.beeconverter.config.BeeConverterConfig;
import io.github.m4rc0sx.beeconverter.process.ConversionProcess;
import io.github.m4rc0sx.beeconverter.registry.ModBlocks;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

/**
 * Lists the machines under "Valid blocks" in the tooltip of the speed upgrades. ProductiveLib
 * builds that list from this event; every mod adds its own machines.
 */
public final class UpgradeTooltips {
  public static final String SPEED_KEY =
      "beeconverter.information.upgrade.upgrade_time.bee_converter";
  public static final String SPEEDIER_KEY =
      "beeconverter.information.upgrade.upgrade_time_2.bee_converter";
  public static final String ENCAGER_SPEED_KEY =
      "beeconverter.information.upgrade.upgrade_time.bee_encager";
  public static final String ENCAGER_SPEEDIER_KEY =
      "beeconverter.information.upgrade.upgrade_time_2.bee_encager";

  /** A machine and the tooltip lines of its Speed and Speedier upgrades. */
  private record Machine(Supplier<? extends Block> block, String speedKey, String speedierKey) {}

  private static final List<Machine> MACHINES =
      List.of(
          new Machine(ModBlocks.BEE_CONVERTER, SPEED_KEY, SPEEDIER_KEY),
          new Machine(ModBlocks.BEE_ENCAGER, ENCAGER_SPEED_KEY, ENCAGER_SPEEDIER_KEY));

  private UpgradeTooltips() {}

  public static void addValidBlock(UpgradeTooltipEvent event) {
    // With entities set, the event is filling an entity filter tooltip instead.
    if (event.getEntities() != null) {
      return;
    }
    Item upgrade = event.getStack().getItem();
    double multiplier = BeeConverterConfig.UPGRADE_SPEED_MULTIPLIER.get();

    for (Machine machine : MACHINES) {
      Component name = Component.translatable(machine.block().get().getDescriptionId());
      if (upgrade == LibItems.UPGRADE_TIME.get()) {
        event.addValidBlock(
            name, machine.speedKey(), ConversionProcess.timeReductionPercent(multiplier, 1));
      } else if (upgrade == LibItems.UPGRADE_TIME_2.get()) {
        event.addValidBlock(
            name, machine.speedierKey(), ConversionProcess.timeReductionPercent(multiplier, 2));
      }
    }
  }
}
