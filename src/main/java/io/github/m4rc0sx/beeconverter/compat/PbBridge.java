package io.github.m4rc0sx.beeconverter.compat;

import cy.jdkdigital.productivebees.ProductiveBees;
import cy.jdkdigital.productivebees.capabilities.attributes.BeeAttributesHandler;
import cy.jdkdigital.productivebees.common.entity.bee.ConfigurableBee;
import cy.jdkdigital.productivebees.common.entity.bee.ProductiveBee;
import cy.jdkdigital.productivebees.common.item.BeeCage;
import cy.jdkdigital.productivebees.common.recipe.BeeConversionRecipe;
import cy.jdkdigital.productivebees.init.ModRecipeTypes;
import cy.jdkdigital.productivebees.setup.BeeData;
import cy.jdkdigital.productivebees.util.BeeHelper;
import cy.jdkdigital.productivebees.util.GeneAttribute;
import cy.jdkdigital.productivebees.util.GeneValue;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.bee.Bee;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeMap;

/**
 * The only class that touches Productive Bees internals. Productive Bees has no public API, so a
 * change in its code should only ever require changes here.
 */
public final class PbBridge {
  private PbBridge() {}

  /** Whether the stack is a Productive Bees cage that currently holds a bee. */
  public static boolean isFilledCage(ItemStack stack) {
    return BeeCage.isFilled(stack);
  }

  /** Whether the stack is any Productive Bees cage, filled or empty. */
  public static boolean isCage(ItemStack stack) {
    return stack.getItem() instanceof BeeCage;
  }

  /**
   * Whether the stack is a spawn egg of a bee: vanilla's, Productive Bees' own and configurable
   * eggs, or another mod's, as long as the entity lives in beehives.
   */
  public static boolean isBeeSpawnEgg(ItemStack stack) {
    if (!(stack.getItem() instanceof SpawnEggItem)) {
      return false;
    }
    EntityType<?> type = SpawnEggItem.getType(stack);
    return type != null && type.builtInRegistryHolder().is(EntityTypeTags.BEEHIVE_INHABITORS);
  }

  /**
   * Builds a cage of the same kind as {@code cage} holding the bee that {@code egg} spawns.
   *
   * <p>The result is always the same for the same egg, so the cages stack: genes Productive Bees
   * would roll at random are fixed to the lowest roll (normal productivity, weak endurance) unless
   * the bee's definition sets them, and the random names some bees get are left out.
   *
   * @return a single filled cage, or empty if the egg does not spawn a bee
   */
  public static ItemStack cageFromEgg(ServerLevel level, ItemStack egg, ItemStack cage) {
    EntityType<?> type = SpawnEggItem.getType(egg);
    if (type == null) {
      return ItemStack.EMPTY;
    }
    Entity created = type.create(level, EntitySpawnReason.SPAWN_ITEM_USE);
    if (!(created instanceof Bee bee)) {
      return ItemStack.EMPTY;
    }
    // Configurable eggs carry the bee type in their entity data, as when the egg is used.
    var entityData = egg.get(DataComponents.ENTITY_DATA);
    if (entityData != null) {
      EntityType.updateCustomEntityTag(level, null, bee, entityData);
    }
    if (bee instanceof ProductiveBee productiveBee) {
      productiveBee.setDefaultAttributes();
      fixRandomGenes(productiveBee);
    }
    bee.setCustomName(null);

    ItemStack result = new ItemStack(cage.getItem());
    BeeCage.captureEntity(bee, result);
    return result;
  }

  /** Replaces the genes rolled at random for a new bee with the lowest roll. */
  private static void fixRandomGenes(ProductiveBee bee) {
    Optional<BeeData.BeeAttributes> defined =
        bee instanceof ConfigurableBee configurable
            ? Optional.ofNullable(configurable.getBeeData()).map(BeeData::attributes)
            : Optional.empty();
    var genes = bee.getData(ProductiveBees.ATTRIBUTE_HANDLER);
    fixGene(
        genes,
        defined,
        BeeData.BeeAttributes::productivity,
        GeneAttribute.PRODUCTIVITY,
        GeneValue.PRODUCTIVITY_NORMAL);
    fixGene(
        genes,
        defined,
        BeeData.BeeAttributes::endurance,
        GeneAttribute.ENDURANCE,
        GeneValue.ENDURANCE_WEAK);
    bee.setData(ProductiveBees.ATTRIBUTE_HANDLER, genes);
  }

  private static void fixGene(
      BeeAttributesHandler genes,
      Optional<BeeData.BeeAttributes> defined,
      Function<BeeData.BeeAttributes, Optional<String>> definedValue,
      GeneAttribute attribute,
      GeneValue lowest) {
    if (defined.flatMap(definedValue).isEmpty()) {
      genes.setAttributeValue(attribute, lowest);
    }
  }

  /**
   * All {@code bee_conversion} recipes in {@code recipes} that match the bee in the cage and the
   * given item.
   */
  public static List<BeeConversionRecipe> findRecipes(
      RecipeMap recipes, ServerLevel level, ItemStack cage, ItemStack item) {
    String beeType = BeeCage.getBeeType(cage);
    if (beeType == null || item.isEmpty()) {
      return List.of();
    }
    var input =
        new BeeHelper.IdentifierInventory(
            beeType, BuiltInRegistries.ITEM.getKey(item.getItem()).toString());

    List<BeeConversionRecipe> matches = new ArrayList<>();
    for (RecipeHolder<BeeConversionRecipe> holder :
        recipes.byType(ModRecipeTypes.BEE_CONVERSION_TYPE.get())) {
      if (holder.value().matches(input, level)) {
        matches.add(holder.value());
      }
    }
    return matches;
  }

  /**
   * Builds the cage that results from converting the bee in {@code cage} with {@code recipe}.
   * Follows {@code BeeHelper.itemInteract}: configurable bees get their type and default
   * attributes, and the new bee inherits genes and age from the old one.
   *
   * @return a single filled cage of the same kind as the input, or empty if the result is not a bee
   */
  public static ItemStack convert(ServerLevel level, ItemStack cage, BeeConversionRecipe recipe) {
    var result = recipe.result.get();
    if (result == null || result.getBeeEntity() == null) {
      return ItemStack.EMPTY;
    }
    // Same spawn reason as Productive Bees uses when converting by hand.
    Entity created = result.getBeeEntity().create(level, EntitySpawnReason.NATURAL);
    if (!(created instanceof Bee newBee)) {
      return ItemStack.EMPTY;
    }
    if (newBee instanceof ConfigurableBee configurable) {
      configurable.setBeeType(result.getBeeType().toString());
      configurable.setDefaultAttributes();
    }

    Bee oldBee = BeeCage.getEntityFromStack(cage, level, true);
    if (oldBee != null) {
      BeeHelper.setOffspringAttributes(newBee, oldBee, oldBee);
      newBee.setAge(oldBee.getAge());
    }

    ItemStack converted = cage.copyWithCount(1);
    BeeCage.captureEntity(newBee, converted);
    return converted;
  }
}
