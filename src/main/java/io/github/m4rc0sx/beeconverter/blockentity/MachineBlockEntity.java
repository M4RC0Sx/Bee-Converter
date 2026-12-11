package io.github.m4rc0sx.beeconverter.blockentity;

import cy.jdkdigital.productivelib.common.block.entity.IUpgradeableBlockEntity;
import cy.jdkdigital.productivelib.common.block.entity.InventoryHandlerHelper;
import cy.jdkdigital.productivelib.registry.LibItems;
import io.github.m4rc0sx.beeconverter.config.BeeConverterConfig;
import io.github.m4rc0sx.beeconverter.menu.MachineMenu;
import io.github.m4rc0sx.beeconverter.process.ConversionProcess;
import java.util.List;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

/**
 * A powered machine with two inputs, one output, an FE buffer and four speed upgrade slots. It
 * works in timed operations: while there is work and room for the result it draws FE every tick,
 * and when the timer runs out {@link #operate} produces the result.
 */
public abstract class MachineBlockEntity<H extends MachineItemHandler> extends BlockEntity
    implements MenuProvider, IUpgradeableBlockEntity {
  public static final int UPGRADE_SLOTS = 4;

  private final H inventory;
  private final MachineEnergy energy;
  // ProductiveLib's handler: one upgrade per slot, filtered to the speed upgrades. Implementing
  // IUpgradeableBlockEntity also enables installing them with sneak + right click.
  private final InventoryHandlerHelper.UpgradeHandler upgrades =
      new InventoryHandlerHelper.UpgradeHandler(
          UPGRADE_SLOTS, this, List.of(LibItems.UPGRADE_TIME.get(), LibItems.UPGRADE_TIME_2.get()));
  private final ConversionProcess process = new ConversionProcess();
  private final ResourceHandler<ItemResource> externalInventory;

  public final ContainerData dataAccess =
      new ContainerData() {
        @Override
        public int get(int index) {
          return switch (index) {
            case MachineMenu.DATA_ENERGY_LOW -> energy.getAmountAsInt() & 0xFFFF;
            case MachineMenu.DATA_ENERGY_HIGH -> energy.getAmountAsInt() >>> 16;
            case MachineMenu.DATA_CAPACITY_LOW -> energy.getCapacityAsInt() & 0xFFFF;
            case MachineMenu.DATA_CAPACITY_HIGH -> energy.getCapacityAsInt() >>> 16;
            case MachineMenu.DATA_PROGRESS -> process.progress();
            case MachineMenu.DATA_MAX_PROGRESS -> operationDuration();
            default -> 0;
          };
        }

        @Override
        public void set(int index, int value) {
          // Read-only on the server; the client copy lives in the menu.
        }

        @Override
        public int getCount() {
          return MachineMenu.DATA_COUNT;
        }
      };

  protected MachineBlockEntity(
      BlockEntityType<?> type,
      BlockPos pos,
      BlockState state,
      Function<Runnable, H> inventoryFactory,
      int energyCapacity) {
    super(type, pos, state);
    this.inventory = inventoryFactory.apply(this::onInventoryChanged);
    this.energy = new MachineEnergy(energyCapacity, this::setChanged);
    this.externalInventory = new ExternalItemHandler(inventory);
  }

  /** Ticks one operation takes without upgrades. */
  protected abstract int baseTicksPerOperation();

  /** FE one operation costs, spread over its ticks. */
  protected abstract int energyPerOperation();

  /** Whether the inputs hold something the machine can work on. */
  protected abstract boolean hasWork(ServerLevel level);

  /** Whether the output can take the result; a full output pauses the machine. */
  protected abstract boolean outputHasRoom(ServerLevel level);

  /** Called when the timer runs out: consumes the inputs and produces the result. */
  protected abstract void operate(ServerLevel level);

  /** Called whenever the inventory changes, to drop anything cached from the inputs. */
  protected void onInputsChanged() {}

  public H getInventory() {
    return inventory;
  }

  /**
   * Handler for hoppers and pipes: no insertion into the output, extraction only from the output.
   */
  public ResourceHandler<ItemResource> getExternalInventory() {
    return externalInventory;
  }

  public EnergyHandler getEnergy() {
    return energy;
  }

  @Override
  public InventoryHandlerHelper.UpgradeHandler getUpgradeHandler() {
    return upgrades;
  }

  /** Upgrades the machine accepts, as ProductiveLib reports them (addons may extend the list). */
  public List<Item> validUpgrades() {
    return upgrades.getValidUpgrades();
  }

  /** Installed speed units: one per Speed upgrade, two per Speedier upgrade. */
  public int speedUnits() {
    return getUpgradeCount(LibItems.UPGRADE_TIME.get())
        + 2 * getUpgradeCount(LibItems.UPGRADE_TIME_2.get());
  }

  /** Ticks the current operation takes with the installed upgrades. */
  public int operationDuration() {
    return ConversionProcess.attemptDuration(
        baseTicksPerOperation(), BeeConverterConfig.UPGRADE_SPEED_MULTIPLIER.get(), speedUnits());
  }

  public static void serverTick(
      Level level, BlockPos pos, BlockState state, MachineBlockEntity<?> machine) {
    if (level instanceof ServerLevel serverLevel) {
      machine.tick(serverLevel);
    }
  }

  private void tick(ServerLevel level) {
    if (!hasWork(level)) {
      resetProgress();
      return;
    }

    // A full output only pauses the machine; progress is kept.
    if (!outputHasRoom(level)) {
      return;
    }

    int duration = operationDuration();
    int energyPerTick = ConversionProcess.energyPerTick(energyPerOperation(), duration);
    if (!energy.tryConsume(energyPerTick)) {
      return;
    }

    if (process.advance(duration)) {
      operate(level);
    }
    setChanged();
  }

  private void resetProgress() {
    if (process.progress() != 0) {
      process.reset();
      setChanged();
    }
  }

  private void onInventoryChanged() {
    onInputsChanged();
    setChanged();
  }

  /** Drops the contents and installed upgrades when the block is broken. */
  @Override
  public void preRemoveSideEffects(BlockPos pos, BlockState state) {
    if (level == null) {
      return;
    }
    for (ResourceHandler<ItemResource> handler : List.of(inventory, upgrades)) {
      for (int slot = 0; slot < handler.size(); slot++) {
        Containers.dropItemStack(
            level,
            pos.getX(),
            pos.getY(),
            pos.getZ(),
            handler.getResource(slot).toStack(handler.getAmountAsInt(slot)));
      }
    }
  }

  @Override
  protected void saveAdditional(ValueOutput output) {
    super.saveAdditional(output);
    inventory.serialize(output.child("inventory"));
    upgrades.serialize(output.child("upgrades"));
    energy.serialize(output.child("energy"));
    output.putInt("progress", process.progress());
  }

  @Override
  protected void loadAdditional(ValueInput input) {
    super.loadAdditional(input);
    inventory.deserialize(input.childOrEmpty("inventory"));
    upgrades.deserialize(input.childOrEmpty("upgrades"));
    energy.deserialize(input.childOrEmpty("energy"));
    process.setProgress(input.getIntOr("progress", 0));
    onInputsChanged();
  }

  @Override
  public Component getDisplayName() {
    return getBlockState().getBlock().getName();
  }

  private record ExternalItemHandler(MachineItemHandler delegate)
      implements ResourceHandler<ItemResource> {
    @Override
    public int size() {
      return delegate.size();
    }

    @Override
    public ItemResource getResource(int index) {
      return delegate.getResource(index);
    }

    @Override
    public long getAmountAsLong(int index) {
      return delegate.getAmountAsLong(index);
    }

    @Override
    public long getCapacityAsLong(int index, ItemResource resource) {
      return delegate.getCapacityAsLong(index, resource);
    }

    @Override
    public boolean isValid(int index, ItemResource resource) {
      return index != MachineItemHandler.SLOT_OUTPUT && delegate.isValid(index, resource);
    }

    @Override
    public int insert(
        int index, ItemResource resource, int amount, TransactionContext transaction) {
      return index == MachineItemHandler.SLOT_OUTPUT
          ? 0
          : delegate.insert(index, resource, amount, transaction);
    }

    @Override
    public int extract(
        int index, ItemResource resource, int amount, TransactionContext transaction) {
      return index == MachineItemHandler.SLOT_OUTPUT
          ? delegate.extract(index, resource, amount, transaction)
          : 0;
    }
  }
}
