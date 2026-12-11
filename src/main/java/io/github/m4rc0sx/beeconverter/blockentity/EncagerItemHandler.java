package io.github.m4rc0sx.beeconverter.blockentity;

import io.github.m4rc0sx.beeconverter.compat.PbBridge;
import net.minecraft.world.item.ItemStack;

/** Bee spawn eggs, empty cages and the filled output cages, which stack. */
public class EncagerItemHandler extends MachineItemHandler {
  public static final int SLOT_EGG = SLOT_INPUT_TOP;
  public static final int SLOT_CAGE = SLOT_INPUT_BOTTOM;

  public EncagerItemHandler(Runnable onChanged) {
    super(onChanged);
  }

  @Override
  protected boolean isValidTopInput(ItemStack stack) {
    return PbBridge.isBeeSpawnEgg(stack);
  }

  @Override
  protected boolean isValidBottomInput(ItemStack stack) {
    return PbBridge.isCage(stack) && !PbBridge.isFilledCage(stack);
  }
}
