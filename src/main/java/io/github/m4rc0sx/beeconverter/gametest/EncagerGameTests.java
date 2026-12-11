package io.github.m4rc0sx.beeconverter.gametest;

import static io.github.m4rc0sx.beeconverter.gametest.GameTestSupport.DEFAULT_TIMEOUT;
import static io.github.m4rc0sx.beeconverter.gametest.GameTestSupport.FULL_ENERGY;
import static io.github.m4rc0sx.beeconverter.gametest.GameTestSupport.beeCage;
import static io.github.m4rc0sx.beeconverter.gametest.GameTestSupport.charge;
import static io.github.m4rc0sx.beeconverter.gametest.GameTestSupport.simulateInsert;
import static io.github.m4rc0sx.beeconverter.gametest.GameTestSupport.slot;
import static io.github.m4rc0sx.beeconverter.gametest.GameTestSupport.tooltipKeys;

import cy.jdkdigital.productivebees.ProductiveBees;
import cy.jdkdigital.productivebees.common.entity.bee.ProductiveBee;
import cy.jdkdigital.productivebees.common.item.BeeCage;
import cy.jdkdigital.productivebees.init.ModItems;
import cy.jdkdigital.productivebees.util.BeeCreator;
import cy.jdkdigital.productivebees.util.GeneAttribute;
import cy.jdkdigital.productivebees.util.GeneValue;
import cy.jdkdigital.productivelib.registry.LibItems;
import io.github.m4rc0sx.beeconverter.BeeConverter;
import io.github.m4rc0sx.beeconverter.blockentity.EncagerBlockEntity;
import io.github.m4rc0sx.beeconverter.blockentity.EncagerItemHandler;
import io.github.m4rc0sx.beeconverter.blockentity.MachineBlockEntity;
import io.github.m4rc0sx.beeconverter.compat.PbBridge;
import io.github.m4rc0sx.beeconverter.compat.UpgradeTooltips;
import io.github.m4rc0sx.beeconverter.config.BeeConverterConfig;
import io.github.m4rc0sx.beeconverter.gametest.ModGameTests.Test;
import io.github.m4rc0sx.beeconverter.process.ConversionProcess;
import io.github.m4rc0sx.beeconverter.registry.ModBlocks;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.transfer.item.ItemResource;

/** End-to-end tests of the Bee Encager with real Productive Bees eggs and cages. */
final class EncagerGameTests {
  // Two unupgraded bees (200 ticks each by default) plus margin.
  private static final int SLOW_TIMEOUT = 600;

  static final List<Test> TESTS =
      List.of(
          new Test(
              "encager_cages_bees_from_spawn_eggs",
              SLOW_TIMEOUT,
              EncagerGameTests::cagesBeesFromSpawnEggs),
          new Test("encager_keeps_the_kind_of_cage", 40, EncagerGameTests::keepsTheKindOfCage),
          new Test(
              "encager_same_egg_always_gives_the_same_cage",
              DEFAULT_TIMEOUT,
              EncagerGameTests::sameEggAlwaysGivesTheSameCage),
          new Test(
              "encager_fixes_random_genes_to_the_lowest_roll",
              DEFAULT_TIMEOUT,
              EncagerGameTests::fixesRandomGenesToTheLowestRoll),
          new Test(
              "encager_accepts_only_bee_eggs_and_empty_cages",
              DEFAULT_TIMEOUT,
              EncagerGameTests::acceptsOnlyBeeEggsAndEmptyCages),
          new Test(
              "encager_pauses_when_output_holds_another_bee",
              SLOW_TIMEOUT,
              EncagerGameTests::pausesWhenOutputHoldsAnotherBee),
          new Test(
              "speed_upgrade_tooltips_list_the_encager",
              DEFAULT_TIMEOUT,
              EncagerGameTests::speedUpgradeTooltipsListTheEncager));

  private EncagerGameTests() {}

  private static void cagesBeesFromSpawnEggs(GameTestHelper helper) {
    EncagerBlockEntity encager = place(helper);
    load(encager, new ItemStack(Items.BEE_SPAWN_EGG, 2), new ItemStack(ModItems.BEE_CAGE.get(), 3));
    charge(encager, FULL_ENERGY);

    int duration = encager.operationDuration();
    int expectedEnergy =
        2
            * ConversionProcess.energyPerTick(
                BeeConverterConfig.ENCAGER_ENERGY_PER_BEE.get(), duration)
            * duration;

    helper.succeedWhen(
        () -> {
          ItemStack output = slot(encager, EncagerItemHandler.SLOT_OUTPUT);
          helper.assertTrue(
              output.getCount() == 2, "both bees should stack in the output: " + output);
          helper.assertTrue(BeeCage.isFilled(output), "the output should hold filled cages");
          helper.assertTrue(
              "minecraft:bee".equals(BeeCage.getBeeType(output)),
              "the caged bee should be a vanilla bee but was " + BeeCage.getBeeType(output));
          helper.assertTrue(
              slot(encager, EncagerItemHandler.SLOT_EGG).isEmpty(), "both eggs should be spent");
          helper.assertTrue(
              slot(encager, EncagerItemHandler.SLOT_CAGE).getCount() == 1,
              "exactly two cages should be spent");
          int spent = FULL_ENERGY - encager.getEnergy().getAmountAsInt();
          helper.assertTrue(
              spent == expectedEnergy,
              "energy spent should be " + expectedEnergy + " but was " + spent);
        });
  }

  private static void keepsTheKindOfCage(GameTestHelper helper) {
    EncagerBlockEntity encager = place(helper);
    installSpeedierUpgrades(encager);
    load(
        encager,
        configurableEgg("productivebees:iron"),
        new ItemStack(ModItems.STURDY_BEE_CAGE.get()));
    charge(encager, FULL_ENERGY);

    helper.succeedWhen(
        () -> {
          ItemStack output = slot(encager, EncagerItemHandler.SLOT_OUTPUT);
          helper.assertTrue(
              output.is(ModItems.STURDY_BEE_CAGE.get()), "a sturdy cage should stay sturdy");
          helper.assertTrue(
              "productivebees:iron".equals(BeeCage.getBeeType(output)),
              "the caged bee should be an iron bee but was " + BeeCage.getBeeType(output));
        });
  }

  /**
   * Caging must not depend on chance. The BeeBee gets a random name half of the time when
   * Productive Bees sets it up, so twenty cages would almost surely differ if names were kept.
   */
  private static void sameEggAlwaysGivesTheSameCage(GameTestHelper helper) {
    var eggs =
        List.of(
            new ItemStack(Items.BEE_SPAWN_EGG),
            new ItemStack(
                BuiltInRegistries.ITEM.getValue(
                    Identifier.fromNamespaceAndPath("productivebees", "spawn_egg_collector_bee"))),
            configurableEgg("productivebees:iron"),
            configurableEgg("productivebees:beebee"));
    ItemStack emptyCage = new ItemStack(ModItems.BEE_CAGE.get());

    for (ItemStack egg : eggs) {
      ItemStack first = PbBridge.cageFromEgg(helper.getLevel(), egg, emptyCage);
      helper.assertTrue(BeeCage.isFilled(first), "a cage should be filled from " + egg);
      for (int i = 0; i < 20; i++) {
        ItemStack again = PbBridge.cageFromEgg(helper.getLevel(), egg, emptyCage);
        helper.assertTrue(
            ItemStack.isSameItemSameComponents(first, again),
            "cages from "
                + egg
                + " should stack: "
                + first.getComponents()
                + " vs "
                + again.getComponents());
      }
    }
    helper.succeed();
  }

  private static void fixesRandomGenesToTheLowestRoll(GameTestHelper helper) {
    ItemStack emptyCage = new ItemStack(ModItems.BEE_CAGE.get());

    // The iron bee defines no genes: both rolled genes get the lowest roll.
    ProductiveBee iron = cagedBee(helper, configurableEgg("productivebees:iron"), emptyCage);
    helper.assertTrue(
        gene(iron, GeneAttribute.PRODUCTIVITY) == GeneValue.PRODUCTIVITY_NORMAL,
        "an iron bee should get normal productivity");
    helper.assertTrue(
        gene(iron, GeneAttribute.ENDURANCE) == GeneValue.ENDURANCE_WEAK,
        "an iron bee should get weak endurance");

    // The BeeBee defines its genes, and those are kept.
    ProductiveBee beeBee = cagedBee(helper, configurableEgg("productivebees:beebee"), emptyCage);
    helper.assertTrue(
        gene(beeBee, GeneAttribute.PRODUCTIVITY) == GeneValue.PRODUCTIVITY_VERY_HIGH,
        "the BeeBee should keep the very high productivity it defines");
    helper.assertTrue(
        gene(beeBee, GeneAttribute.TEMPER) == GeneValue.TEMPER_AGGRESSIVE,
        "the BeeBee should keep the aggressive temper it defines");
    helper.succeed();
  }

  private static void acceptsOnlyBeeEggsAndEmptyCages(GameTestHelper helper) {
    var external = place(helper).getExternalInventory();
    ItemStack beeEgg = new ItemStack(Items.BEE_SPAWN_EGG);
    ItemStack emptyCage = new ItemStack(ModItems.BEE_CAGE.get());

    helper.assertTrue(
        simulateInsert(external, EncagerItemHandler.SLOT_EGG, beeEgg) == 1,
        "a bee spawn egg should be accepted");
    helper.assertTrue(
        simulateInsert(
                external, EncagerItemHandler.SLOT_EGG, configurableEgg("productivebees:iron"))
            == 1,
        "a configurable bee spawn egg should be accepted");
    helper.assertTrue(
        simulateInsert(external, EncagerItemHandler.SLOT_EGG, new ItemStack(Items.ZOMBIE_SPAWN_EGG))
            == 0,
        "a spawn egg of something other than a bee must be rejected");
    helper.assertTrue(
        simulateInsert(external, EncagerItemHandler.SLOT_EGG, emptyCage) == 0,
        "a cage must not be accepted as the egg");
    helper.assertTrue(
        simulateInsert(external, EncagerItemHandler.SLOT_CAGE, emptyCage) == 1,
        "an empty cage should be accepted");
    helper.assertTrue(
        simulateInsert(
                external,
                EncagerItemHandler.SLOT_CAGE,
                new ItemStack(ModItems.STURDY_BEE_CAGE.get()))
            == 1,
        "an empty sturdy cage should be accepted");
    helper.assertTrue(
        simulateInsert(external, EncagerItemHandler.SLOT_CAGE, beeCage(helper)) == 0,
        "a filled cage must be rejected");
    helper.assertTrue(
        simulateInsert(external, EncagerItemHandler.SLOT_CAGE, beeEgg) == 0,
        "an egg must not be accepted as the cage");
    helper.assertTrue(
        simulateInsert(external, EncagerItemHandler.SLOT_OUTPUT, beeCage(helper)) == 0,
        "the output must reject insertion");
    helper.succeed();
  }

  private static void pausesWhenOutputHoldsAnotherBee(GameTestHelper helper) {
    EncagerBlockEntity encager = place(helper);
    ItemStack emptyCage = new ItemStack(ModItems.BEE_CAGE.get());
    ItemStack ironCage =
        PbBridge.cageFromEgg(helper.getLevel(), configurableEgg("productivebees:iron"), emptyCage);
    encager.getInventory().setStack(EncagerItemHandler.SLOT_OUTPUT, ironCage);
    load(encager, new ItemStack(Items.BEE_SPAWN_EGG), emptyCage.copyWithCount(2));
    charge(encager, FULL_ENERGY);

    helper.runAfterDelay(
        encager.operationDuration() + 20L,
        () -> {
          helper.assertTrue(
              slot(encager, EncagerItemHandler.SLOT_EGG).getCount() == 1,
              "no egg should be spent while the output holds another bee");
          helper.assertTrue(
              encager.getEnergy().getAmountAsInt() == FULL_ENERGY,
              "no energy should be spent while the output holds another bee");
          helper.succeed();
        });
  }

  private static void speedUpgradeTooltipsListTheEncager(GameTestHelper helper) {
    helper.assertTrue(
        tooltipKeys(LibItems.UPGRADE_TIME.get()).contains(UpgradeTooltips.ENCAGER_SPEED_KEY),
        "the Speed upgrade tooltip should list the Bee Encager");
    helper.assertTrue(
        tooltipKeys(LibItems.UPGRADE_TIME_2.get()).contains(UpgradeTooltips.ENCAGER_SPEEDIER_KEY),
        "the Speedier upgrade tooltip should list the Bee Encager");
    helper.assertTrue(
        tooltipKeys(LibItems.UPGRADE_PRODUCTIVITY.get()).stream()
            .noneMatch(key -> key.startsWith(BeeConverter.MOD_ID)),
        "upgrades the machines do not accept must not list them");
    helper.succeed();
  }

  private static EncagerBlockEntity place(GameTestHelper helper) {
    return GameTestSupport.place(helper, ModBlocks.BEE_ENCAGER.get(), EncagerBlockEntity.class);
  }

  private static void load(EncagerBlockEntity encager, ItemStack eggs, ItemStack cages) {
    encager.getInventory().setStack(EncagerItemHandler.SLOT_EGG, eggs);
    encager.getInventory().setStack(EncagerItemHandler.SLOT_CAGE, cages);
  }

  private static void installSpeedierUpgrades(MachineBlockEntity<?> machine) {
    for (int i = 0; i < MachineBlockEntity.UPGRADE_SLOTS; i++) {
      machine.getUpgradeHandler().set(i, ItemResource.of(LibItems.UPGRADE_TIME_2.get()), 1);
    }
  }

  /** The configurable spawn egg Productive Bees makes for {@code beeType}. */
  private static ItemStack configurableEgg(String beeType) {
    return BeeCreator.getSpawnEgg(Identifier.parse(beeType));
  }

  private static ProductiveBee cagedBee(GameTestHelper helper, ItemStack egg, ItemStack cage) {
    ItemStack filled = PbBridge.cageFromEgg(helper.getLevel(), egg, cage);
    if (BeeCage.getEntityFromStack(filled, helper.getLevel(), true) instanceof ProductiveBee bee) {
      return bee;
    }
    throw helper.assertionException("the cage from " + egg + " should hold a Productive Bees bee");
  }

  private static GeneValue gene(ProductiveBee bee, GeneAttribute attribute) {
    return bee.getData(ProductiveBees.ATTRIBUTE_HANDLER).getAttributeValue(attribute);
  }
}
