package io.github.m4rc0sx.beeconverter.blockentity;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemStacksResourceHandler;

/**
 * Inventory of a machine: two inputs and one output. Nothing can be inserted into the output; the
 * machine fills it with {@link #setStack}. Subclasses decide what each input accepts.
 */
public abstract class MachineItemHandler extends ItemStacksResourceHandler {
  public static final int SLOT_INPUT_TOP = 0;
  public static final int SLOT_INPUT_BOTTOM = 1;
  public static final int SLOT_OUTPUT = 2;

  private final Runnable onChanged;

  protected MachineItemHandler(Runnable onChanged) {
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

  /** Removes one item from {@code slot}. */
  public void shrink(int slot) {
    ItemStack stack = getStack(slot);
    stack.shrink(1);
    setStack(slot, stack);
  }

  @Override
  public boolean isValid(int index, ItemResource resource) {
    return switch (index) {
      case SLOT_INPUT_TOP -> isValidTopInput(resource.toStack());
      case SLOT_INPUT_BOTTOM -> isValidBottomInput(resource.toStack());
      default -> false;
    };
  }

  protected abstract boolean isValidTopInput(ItemStack stack);

  protected abstract boolean isValidBottomInput(ItemStack stack);

  @Override
  protected void onContentsChanged(int index, ItemStack previousContents) {
    onChanged.run();
  }
}
