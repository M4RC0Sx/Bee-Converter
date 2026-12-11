package io.github.m4rc0sx.beeconverter.blockentity;

import cy.jdkdigital.productivebees.common.recipe.BeeConversionRecipe;
import io.github.m4rc0sx.beeconverter.BeeConverter;
import io.github.m4rc0sx.beeconverter.compat.PbBridge;
import io.github.m4rc0sx.beeconverter.config.BeeConverterConfig;
import io.github.m4rc0sx.beeconverter.menu.ConverterMenu;
import io.github.m4rc0sx.beeconverter.process.ConversionProcess;
import io.github.m4rc0sx.beeconverter.registry.ModBlockEntities;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeMap;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Converts a caged bee with Productive Bees' {@code bee_conversion} recipes. Each operation is one
 * attempt: it spends one item and rolls the recipe's chance.
 */
public class ConverterBlockEntity extends MachineBlockEntity<ConverterItemHandler> {
  // Recipe lookup walks every bee_conversion recipe, so it is cached until the inputs change or
  // recipes reload. A reload keeps the RecipeManager but replaces its RecipeMap.
  private boolean recipesDirty = true;
  @Nullable private RecipeMap cachedRecipeMap;
  private List<BeeConversionRecipe> cachedRecipes = List.of();

  public ConverterBlockEntity(BlockPos pos, BlockState state) {
    super(
        ModBlockEntities.BEE_CONVERTER.get(),
        pos,
        state,
        ConverterItemHandler::new,
        BeeConverterConfig.ENERGY_CAPACITY.get());
  }

  @Override
  protected int baseTicksPerOperation() {
    return BeeConverterConfig.TICKS_PER_ATTEMPT.get();
  }

  @Override
  protected int energyPerOperation() {
    return BeeConverterConfig.ENERGY_PER_ATTEMPT.get();
  }

  @Override
  protected boolean hasWork(ServerLevel level) {
    return !matchingRecipes(level).isEmpty();
  }

  @Override
  protected boolean outputHasRoom(ServerLevel level) {
    return getInventory().getResource(ConverterItemHandler.SLOT_OUTPUT).isEmpty();
  }

  @Override
  protected void operate(ServerLevel level) {
    ConverterItemHandler inventory = getInventory();
    ItemStack cage = inventory.getStack(ConverterItemHandler.SLOT_CAGE);
    List<BeeConversionRecipe> recipes = matchingRecipes(level);
    var attempt =
        ConversionProcess.attempt(recipes.stream().map(r -> r.chance).toList(), level.getRandom());

    // The item is spent even when the roll fails, as when converting by hand.
    inventory.shrink(ConverterItemHandler.SLOT_ITEM);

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

  private List<BeeConversionRecipe> matchingRecipes(ServerLevel level) {
    RecipeMap recipeMap = level.recipeAccess().recipeMap();
    if (recipesDirty || recipeMap != cachedRecipeMap) {
      ItemStack cage = getInventory().getStack(ConverterItemHandler.SLOT_CAGE);
      ItemStack item = getInventory().getStack(ConverterItemHandler.SLOT_ITEM);
      cachedRecipes =
          cage.isEmpty() || item.isEmpty()
              ? List.of()
              : PbBridge.findRecipes(recipeMap, level, cage, item);
      cachedRecipeMap = recipeMap;
      recipesDirty = false;
    }
    return cachedRecipes;
  }

  @Override
  protected void onInputsChanged() {
    recipesDirty = true;
  }

  @Nullable
  @Override
  public AbstractContainerMenu createMenu(
      int containerId, Inventory playerInventory, Player player) {
    return new ConverterMenu(containerId, playerInventory, this);
  }
}
