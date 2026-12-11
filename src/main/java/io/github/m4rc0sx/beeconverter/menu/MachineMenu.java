package io.github.m4rc0sx.beeconverter.menu;

import io.github.m4rc0sx.beeconverter.blockentity.MachineBlockEntity;
import io.github.m4rc0sx.beeconverter.blockentity.MachineItemHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.transfer.item.ResourceHandlerSlot;

/** Menu shared by the machines: two inputs, the output, four upgrade slots and the player. */
public abstract class MachineMenu extends AbstractContainerMenu {
  // Container data is sent as 16-bit values, so energy values are split into two halves.
  public static final int DATA_ENERGY_LOW = 0;
  public static final int DATA_ENERGY_HIGH = 1;
  public static final int DATA_CAPACITY_LOW = 2;
  public static final int DATA_CAPACITY_HIGH = 3;
  public static final int DATA_PROGRESS = 4;
  public static final int DATA_MAX_PROGRESS = 5;
  public static final int DATA_COUNT = 6;

  // Slot layout, shared with the screen texture. Upgrades sit in a column right of the main panel,
  // where Productive Bees machines keep theirs.
  public static final int INPUT_TOP_X = 44;
  public static final int INPUT_TOP_Y = 20;
  public static final int INPUT_BOTTOM_X = 44;
  public static final int INPUT_BOTTOM_Y = 50;
  public static final int OUTPUT_X = 116;
  public static final int OUTPUT_Y = 35;
  public static final int UPGRADE_X = 178;
  public static final int UPGRADE_Y = 8;

  private static final int MACHINE_SLOTS = 3;
  private static final int UPGRADES_END = MACHINE_SLOTS + MachineBlockEntity.UPGRADE_SLOTS;
  private static final int PLAYER_END = UPGRADES_END + 36;

  private final MachineBlockEntity<?> machine;
  private final Block block;
  private final ContainerLevelAccess access;
  private final ContainerData data;

  /**
   * @param data the machine's {@code dataAccess} on the server, a fresh {@link SimpleContainerData}
   *     of {@link #DATA_COUNT} values on the client
   */
  protected MachineMenu(
      MenuType<?> type,
      int containerId,
      Inventory playerInventory,
      MachineBlockEntity<?> machine,
      ContainerData data,
      Block block) {
    super(type, containerId);
    this.machine = machine;
    this.block = block;
    this.access = ContainerLevelAccess.create(machine.getLevel(), machine.getBlockPos());
    this.data = data;

    // The output slot rejects placing items because the handler never accepts them there.
    MachineItemHandler inventory = machine.getInventory();
    addSlot(
        new ResourceHandlerSlot(
            inventory,
            inventory::set,
            MachineItemHandler.SLOT_INPUT_TOP,
            INPUT_TOP_X,
            INPUT_TOP_Y));
    addSlot(
        new ResourceHandlerSlot(
            inventory,
            inventory::set,
            MachineItemHandler.SLOT_INPUT_BOTTOM,
            INPUT_BOTTOM_X,
            INPUT_BOTTOM_Y));
    addSlot(
        new ResourceHandlerSlot(
            inventory, inventory::set, MachineItemHandler.SLOT_OUTPUT, OUTPUT_X, OUTPUT_Y));

    var upgrades = machine.getUpgradeHandler();
    for (int i = 0; i < MachineBlockEntity.UPGRADE_SLOTS; i++) {
      addSlot(new ResourceHandlerSlot(upgrades, upgrades::set, i, UPGRADE_X, UPGRADE_Y + i * 18));
    }

    for (int row = 0; row < 3; row++) {
      for (int col = 0; col < 9; col++) {
        addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, 84 + row * 18));
      }
    }
    for (int col = 0; col < 9; col++) {
      addSlot(new Slot(playerInventory, col, 8 + col * 18, 142));
    }

    addDataSlots(data);
  }

  /** The client copy of the machine at the position the server synced. */
  protected static <T extends MachineBlockEntity<?>> T clientMachine(
      Inventory playerInventory, BlockPos pos, Class<T> type) {
    if (type.isInstance(playerInventory.player.level().getBlockEntity(pos))) {
      return type.cast(playerInventory.player.level().getBlockEntity(pos));
    }
    throw new IllegalStateException("No " + type.getSimpleName() + " at " + pos);
  }

  public MachineBlockEntity<?> machine() {
    return machine;
  }

  public int energy() {
    return combine(data.get(DATA_ENERGY_LOW), data.get(DATA_ENERGY_HIGH));
  }

  public int capacity() {
    return combine(data.get(DATA_CAPACITY_LOW), data.get(DATA_CAPACITY_HIGH));
  }

  /**
   * Rebuilds an int from its synced halves. Values arrive on the client as signed shorts, so the
   * low half must be masked or anything with bit 15 set turns negative.
   */
  static int combine(int low, int high) {
    return (low & 0xFFFF) | ((high & 0xFFFF) << 16);
  }

  public int progress() {
    return data.get(DATA_PROGRESS);
  }

  /** Ticks per operation with the installed upgrades. */
  public int maxProgress() {
    return data.get(DATA_MAX_PROGRESS);
  }

  @Override
  public ItemStack quickMoveStack(Player player, int index) {
    Slot slot = slots.get(index);
    if (!slot.hasItem()) {
      return ItemStack.EMPTY;
    }
    ItemStack stack = slot.getItem();
    ItemStack original = stack.copy();

    if (index < UPGRADES_END) {
      if (!moveItemStackTo(stack, UPGRADES_END, PLAYER_END, true)) {
        return ItemStack.EMPTY;
      }
    } else if (!moveItemStackTo(stack, MACHINE_SLOTS, UPGRADES_END, false)
        // Upgrades are tried first so they never end up in the conversion item slot.
        && !moveItemStackTo(stack, 0, MachineItemHandler.SLOT_OUTPUT, false)) {
      return ItemStack.EMPTY;
    }

    if (stack.isEmpty()) {
      slot.setByPlayer(ItemStack.EMPTY);
    } else {
      slot.setChanged();
    }
    if (stack.getCount() == original.getCount()) {
      return ItemStack.EMPTY;
    }
    slot.onTake(player, stack);
    return original;
  }

  @Override
  public boolean stillValid(Player player) {
    return stillValid(access, player, block);
  }
}
