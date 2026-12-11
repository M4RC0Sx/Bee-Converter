package io.github.m4rc0sx.beeconverter.blockentity;

import cy.jdkdigital.productivelib.common.item.AbstractUpgradeItem;
import io.github.m4rc0sx.beeconverter.compat.PbBridge;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.item.ItemResource;

/** Filled input cage, conversion item and converted output cage. */
public class ConverterItemHandler extends MachineItemHandler {
  public static final int SLOT_CAGE = SLOT_INPUT_TOP;
  public static final int SLOT_ITEM = SLOT_INPUT_BOTTOM;

  public ConverterItemHandler(Runnable onChanged) {
    super(onChanged);
  }

  @Override
  protected boolean isValidTopInput(ItemStack stack) {
    return PbBridge.isFilledCage(stack);
  }

  @Override
  protected boolean isValidBottomInput(ItemStack stack) {
    // Cages and upgrades never act as a conversion item; rejecting them stops shift-clicks landing
    // here.
    return !PbBridge.isCage(stack) && !(stack.getItem() instanceof AbstractUpgradeItem);
  }

  @Override
  protected int getCapacity(int index, ItemResource resource) {
    return index == SLOT_ITEM ? super.getCapacity(index, resource) : 1;
  }
}
