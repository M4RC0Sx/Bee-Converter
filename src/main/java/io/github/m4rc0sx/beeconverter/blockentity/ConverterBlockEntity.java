package io.github.m4rc0sx.beeconverter.blockentity;

import cy.jdkdigital.productivebees.common.recipe.BeeConversionRecipe;
import cy.jdkdigital.productivelib.common.block.entity.IUpgradeableBlockEntity;
import cy.jdkdigital.productivelib.common.block.entity.InventoryHandlerHelper;
import cy.jdkdigital.productivelib.registry.LibItems;
import io.github.m4rc0sx.beeconverter.BeeConverter;
import io.github.m4rc0sx.beeconverter.compat.PbBridge;
import io.github.m4rc0sx.beeconverter.config.BeeConverterConfig;
import io.github.m4rc0sx.beeconverter.menu.ConverterMenu;
import io.github.m4rc0sx.beeconverter.process.ConversionProcess;
import io.github.m4rc0sx.beeconverter.registry.ModBlockEntities;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeMap;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

public class ConverterBlockEntity extends BlockEntity
    implements MenuProvider, IUpgradeableBlockEntity {
  public static final int UPGRADE_SLOTS = 4;

  private final ConverterItemHandler inventory = new ConverterItemHandler(this::onInventoryChanged);
  private final ConverterEnergy energy =
      new ConverterEnergy(BeeConverterConfig.ENERGY_CAPACITY.get(), this::setChanged);
  // ProductiveLib's handler: one upgrade per slot, filtered to the speed upgrades. Implementing
  // IUpgradeableBlockEntity also enables installing them with sneak + right click.
  private final InventoryHandlerHelper.UpgradeHandler upgrades =
      new InventoryHandlerHelper.UpgradeHandler(
          UPGRADE_SLOTS, this, List.of(LibItems.UPGRADE_TIME.get(), LibItems.UPGRADE_TIME_2.get()));
  private final ConversionProcess process = new ConversionProcess();
  private final ResourceHandler<ItemResource> externalInventory =
      new ExternalItemHandler(inventory);

  // Recipe lookup walks every bee_conversion recipe, so it is cached until the inputs change or
  // recipes reload. A reload keeps the RecipeManager but replaces its RecipeMap.
  private boolean recipesDirty = true;
  @Nullable private RecipeMap cachedRecipeMap;
  private List<BeeConversionRecipe> cachedRecipes = List.of();

  public final ContainerData dataAccess =
      new ContainerData() {
        @Override
        public int get(int index) {
          return switch (index) {
            case ConverterMenu.DATA_ENERGY_LOW -> energy.getAmountAsInt() & 0xFFFF;
            case ConverterMenu.DATA_ENERGY_HIGH -> energy.getAmountAsInt() >>> 16;
            case ConverterMenu.DATA_CAPACITY_LOW -> energy.getCapacityAsInt() & 0xFFFF;
            case ConverterMenu.DATA_CAPACITY_HIGH -> energy.getCapacityAsInt() >>> 16;
            case ConverterMenu.DATA_PROGRESS -> process.progress();
            case ConverterMenu.DATA_MAX_PROGRESS -> attemptDuration();
            default -> 0;
          };
        }

        @Override
        public void set(int index, int value) {
          // Read-only on the server; the client copy lives in the menu.
        }

        @Override
        public int getCount() {
          return ConverterMenu.DATA_COUNT;
        }
      };

  public ConverterBlockEntity(BlockPos pos, BlockState state) {
    super(ModBlockEntities.BEE_CONVERTER.get(), pos, state);
  }

  public ConverterItemHandler getInventory() {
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

  /** Ticks the current attempt takes with the installed upgrades. */
  public int attemptDuration() {
    return ConversionProcess.attemptDuration(
        BeeConverterConfig.TICKS_PER_ATTEMPT.get(),
        BeeConverterConfig.UPGRADE_SPEED_MULTIPLIER.get(),
        speedUnits());
  }

  public static void serverTick(
      Level level, BlockPos pos, BlockState state, ConverterBlockEntity converter) {
    if (level instanceof ServerLevel serverLevel) {
      converter.tick(serverLevel);
    }
  }

  private void tick(ServerLevel level) {
    ItemStack cage = inventory.getStack(ConverterItemHandler.SLOT_CAGE);
    ItemStack item = inventory.getStack(ConverterItemHandler.SLOT_ITEM);

    if (cage.isEmpty() || item.isEmpty()) {
      resetProgress();
      return;
    }

    List<BeeConversionRecipe> recipes = matchingRecipes(level, cage, item);
    if (recipes.isEmpty()) {
      resetProgress();
      return;
    }

    // A full output only pauses the machine; progress is kept.
    if (!inventory.getResource(ConverterItemHandler.SLOT_OUTPUT).isEmpty()) {
      return;
    }

    int duration = attemptDuration();
    int energyPerTick =
        ConversionProcess.energyPerTick(BeeConverterConfig.ENERGY_PER_ATTEMPT.get(), duration);
    if (!energy.tryConsume(energyPerTick)) {
      return;
    }

    if (process.advance(duration)) {
      runAttempt(level, cage, recipes);
    }
    setChanged();
  }

  private void runAttempt(ServerLevel level, ItemStack cage, List<BeeConversionRecipe> recipes) {
    var attempt =
        ConversionProcess.attempt(recipes.stream().map(r -> r.chance).toList(), level.getRandom());

    // The item is spent even when the roll fails, as when converting by hand.
    ItemStack item = inventory.getStack(ConverterItemHandler.SLOT_ITEM);
    item.shrink(1);
    inventory.setStack(ConverterItemHandler.SLOT_ITEM, item);

    if (attempt.converted()) {
      ItemStack converted = PbBridge.convert(level, cage, recipes.get(attempt.recipeIndex()));
      if (converted.isEmpty()) {
        BeeConverter.LOGGER.warn(
            "Bee conversion at {} produced no bee; the recipe result may be broken", worldPosition);
      } else {
        inventory.setStack(ConverterItemHandler.SLOT_CAGE, ItemStack.EMPTY);
        inventory.setStack(ConverterItemHandler.SLOT_OUTPUT, converted);
      }
    }
  }

  private List<BeeConversionRecipe> matchingRecipes(
      ServerLevel level, ItemStack cage, ItemStack item) {
    RecipeMap recipeMap = level.recipeAccess().recipeMap();
    if (recipesDirty || recipeMap != cachedRecipeMap) {
      cachedRecipes = PbBridge.findRecipes(recipeMap, level, cage, item);
      cachedRecipeMap = recipeMap;
      recipesDirty = false;
    }
    return cachedRecipes;
  }

  private void resetProgress() {
    if (process.progress() != 0) {
      process.reset();
      setChanged();
    }
  }

  private void onInventoryChanged() {
    recipesDirty = true;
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
    recipesDirty = true;
  }

  @Override
  public Component getDisplayName() {
    return Component.translatable("block.beeconverter.bee_converter");
  }

  @Nullable
  @Override
  public AbstractContainerMenu createMenu(
      int containerId, Inventory playerInventory, Player player) {
    return new ConverterMenu(containerId, playerInventory, this);
  }

  private record ExternalItemHandler(ConverterItemHandler delegate)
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
      return index != ConverterItemHandler.SLOT_OUTPUT && delegate.isValid(index, resource);
    }

    @Override
    public int insert(
        int index, ItemResource resource, int amount, TransactionContext transaction) {
      return index == ConverterItemHandler.SLOT_OUTPUT
          ? 0
          : delegate.insert(index, resource, amount, transaction);
    }

    @Override
    public int extract(
        int index, ItemResource resource, int amount, TransactionContext transaction) {
      return index == ConverterItemHandler.SLOT_OUTPUT
          ? delegate.extract(index, resource, amount, transaction)
          : 0;
    }
  }
}
