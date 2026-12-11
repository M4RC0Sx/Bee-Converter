package io.github.m4rc0sx.beeconverter.blockentity;

import io.github.m4rc0sx.beeconverter.compat.PbBridge;
import io.github.m4rc0sx.beeconverter.config.BeeConverterConfig;
import io.github.m4rc0sx.beeconverter.menu.EncagerMenu;
import io.github.m4rc0sx.beeconverter.registry.ModBlockEntities;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Turns a bee spawn egg and an empty cage into a caged bee. The bee always comes out the same for
 * the same egg, so the filled cages stack in the output.
 */
public class EncagerBlockEntity extends MachineBlockEntity<EncagerItemHandler> {
  // Building the caged bee creates an entity, so the result is cached until the kind of egg or
  // cage changes. Using up the inputs keeps the cache as long as more of the same are left.
  private ItemStack cachedEgg = ItemStack.EMPTY;
  @Nullable private Item cachedCage;
  private ItemStack cachedResult = ItemStack.EMPTY;
  private boolean resultDirty = true;

  public EncagerBlockEntity(BlockPos pos, BlockState state) {
    super(
        ModBlockEntities.BEE_ENCAGER.get(),
        pos,
        state,
        EncagerItemHandler::new,
        BeeConverterConfig.ENCAGER_ENERGY_CAPACITY.get());
  }

  @Override
  protected int baseTicksPerOperation() {
    return BeeConverterConfig.ENCAGER_TICKS_PER_BEE.get();
  }

  @Override
  protected int energyPerOperation() {
    return BeeConverterConfig.ENCAGER_ENERGY_PER_BEE.get();
  }

  @Override
  protected boolean hasWork(ServerLevel level) {
    return !result(level).isEmpty();
  }

  @Override
  protected boolean outputHasRoom(ServerLevel level) {
    ItemStack output = getInventory().getStack(EncagerItemHandler.SLOT_OUTPUT);
    return output.isEmpty()
        || (ItemStack.isSameItemSameComponents(output, result(level))
            && output.getCount() < output.getMaxStackSize());
  }

  @Override
  protected void operate(ServerLevel level) {
    EncagerItemHandler inventory = getInventory();
    ItemStack output = inventory.getStack(EncagerItemHandler.SLOT_OUTPUT);
    if (output.isEmpty()) {
      output = result(level).copy();
    } else {
      output.grow(1);
    }
    inventory.shrink(EncagerItemHandler.SLOT_EGG);
    inventory.shrink(EncagerItemHandler.SLOT_CAGE);
    inventory.setStack(EncagerItemHandler.SLOT_OUTPUT, output);
  }

  /** The filled cage the current inputs make, or empty if they make nothing. */
  private ItemStack result(ServerLevel level) {
    if (resultDirty) {
      ItemStack egg = getInventory().getStack(EncagerItemHandler.SLOT_EGG);
      ItemStack cage = getInventory().getStack(EncagerItemHandler.SLOT_CAGE);
      if (egg.isEmpty() || cage.isEmpty()) {
        cachedResult = ItemStack.EMPTY;
      } else if (!ItemStack.isSameItemSameComponents(egg, cachedEgg)
          || cage.getItem() != cachedCage
          || cachedResult.isEmpty()) {
        cachedResult = PbBridge.cageFromEgg(level, egg, cage);
        cachedEgg = egg.copyWithCount(1);
        cachedCage = cage.getItem();
      }
      resultDirty = false;
    }
    return cachedResult;
  }

  @Override
  protected void onInputsChanged() {
    resultDirty = true;
  }

  @Nullable
  @Override
  public AbstractContainerMenu createMenu(
      int containerId, Inventory playerInventory, Player player) {
    return new EncagerMenu(containerId, playerInventory, this);
  }
}
