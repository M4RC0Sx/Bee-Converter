package io.github.m4rc0sx.beeconverter.blockentity;

import cy.jdkdigital.productivelib.common.item.AbstractUpgradeItem;
import io.github.m4rc0sx.beeconverter.compat.PbBridge;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemStacksResourceHandler;

/**
 * Three slots: filled input cage, conversion item, converted output cage. Nothing can be inserted
 * into the output; the machine fills it with {@link #set}.
 */
public class ConverterItemHandler extends ItemStacksResourceHandler {
  public static final int SLOT_CAGE = 0;
  public static final int SLOT_ITEM = 1;
  public static final int SLOT_OUTPUT = 2;

  private final Runnable onChanged;

  public ConverterItemHandler(Runnable onChanged) {
    super(3);
    this.onChanged = onChanged;
  }

  /** A copy of the stack in {@code slot}. */
  public ItemStack getStack(int slot) {
    return getResource(slot).toStack(getAmountAsInt(slot));
  }

  /** Replaces the contents of {@code slot}, bypassing the slot rules. */
  public void setStack(int slot, ItemStack stack) {
    set(slot, ItemResource.of(stack), stack.getCount());
  }

  @Override
  public boolean isValid(int index, ItemResource resource) {
    ItemStack stack = resource.toStack();
    return switch (index) {
      case SLOT_CAGE -> PbBridge.isFilledCage(stack);
      // Cages and upgrades never act as a conversion item; rejecting them stops shift-clicks
      // landing here.
      case SLOT_ITEM ->
          !PbBridge.isCage(stack) && !(stack.getItem() instanceof AbstractUpgradeItem);
      default -> false;
    };
  }

  @Override
  protected int getCapacity(int index, ItemResource resource) {
    return index == SLOT_ITEM ? super.getCapacity(index, resource) : 1;
  }

  @Override
  protected void onContentsChanged(int index, ItemStack previousContents) {
    onChanged.run();
  }
}
