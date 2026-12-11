package io.github.m4rc0sx.beeconverter.gametest;

import cy.jdkdigital.productivebees.common.item.BeeCage;
import cy.jdkdigital.productivebees.init.ModItems;
import cy.jdkdigital.productivelib.event.UpgradeTooltipEvent;
import cy.jdkdigital.productivelib.registry.LibItems;
import io.github.m4rc0sx.beeconverter.BeeConverter;
import io.github.m4rc0sx.beeconverter.blockentity.ConverterBlockEntity;
import io.github.m4rc0sx.beeconverter.blockentity.ConverterItemHandler;
import io.github.m4rc0sx.beeconverter.compat.UpgradeTooltips;
import io.github.m4rc0sx.beeconverter.config.BeeConverterConfig;
import io.github.m4rc0sx.beeconverter.process.ConversionProcess;
import io.github.m4rc0sx.beeconverter.registry.ModBlocks;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.bee.Bee;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/**
 * End-to-end tests of the machine against the real Productive Bees recipes. The default recipe
 * {@code minecraft:bee + minecraft:hopper -> productivebees:collector_bee} has a chance of 1, so
 * the outcome is deterministic.
 *
 * <p>This package is left out of the released jar: only {@link #register} is called from the mod,
 * and only when GameTests are enabled.
 */
public final class ConverterGameTests {
  private static final Identifier STRUCTURE = id("empty");
  private static final BlockPos POS = new BlockPos(2, 1, 2);
  private static final int FULL_ENERGY = 10_000;
  private static final int DEFAULT_TIMEOUT = 100;
  // Longer than one unupgraded attempt (400 ticks by default) plus margin.
  private static final int SLOW_TIMEOUT = 600;

  /** Every test: name, timeout in ticks and the test itself. */
  private record Test(String name, int timeoutTicks, Consumer<GameTestHelper> function) {}

  private static final List<Test> TESTS =
      List.of(
          new Test(
              "converts_bee_into_output", SLOW_TIMEOUT, ConverterGameTests::convertsBeeIntoOutput),
          new Test(
              "four_speedier_upgrades_convert_almost_instantly",
              40,
              ConverterGameTests::fourSpeedierUpgradesConvertAlmostInstantly),
          new Test(
              "accepts_only_speed_upgrades_one_per_slot",
              DEFAULT_TIMEOUT,
              ConverterGameTests::acceptsOnlySpeedUpgradesOnePerSlot),
          new Test(
              "does_nothing_without_energy",
              SLOW_TIMEOUT,
              ConverterGameTests::doesNothingWithoutEnergy),
          new Test(
              "ignores_item_without_recipe",
              SLOW_TIMEOUT,
              ConverterGameTests::ignoresItemWithoutRecipe),
          new Test(
              "pauses_when_output_is_occupied",
              SLOW_TIMEOUT,
              ConverterGameTests::pausesWhenOutputIsOccupied),
          new Test(
              "external_handler_only_extracts_output",
              DEFAULT_TIMEOUT,
              ConverterGameTests::externalHandlerOnlyExtractsOutput),
          new Test(
              "survives_save_and_load", DEFAULT_TIMEOUT, ConverterGameTests::survivesSaveAndLoad),
          new Test(
              "speed_upgrade_tooltips_list_the_converter",
              DEFAULT_TIMEOUT,
              ConverterGameTests::speedUpgradeTooltipsListTheConverter));

  private ConverterGameTests() {}

  /** Registers the test functions and their test instances on the mod bus. */
  public static void register(IEventBus modEventBus) {
    DeferredRegister<Consumer<GameTestHelper>> functions =
        DeferredRegister.create(Registries.TEST_FUNCTION, BeeConverter.MOD_ID);
    for (Test test : TESTS) {
      functions.register(test.name(), test::function);
    }
    functions.register(modEventBus);
    modEventBus.addListener(ConverterGameTests::registerTests);
  }

  private static void registerTests(RegisterGameTestsEvent event) {
    var environment = event.registerEnvironment(id("default"));
    for (Test test : TESTS) {
      var function = ResourceKey.create(Registries.TEST_FUNCTION, id(test.name()));
      var data = new TestData<>(environment, STRUCTURE, test.timeoutTicks(), 0, true);
      event.registerTest(id(test.name()), new FunctionGameTestInstance(function, data));
    }
  }

  private static Identifier id(String path) {
    return Identifier.fromNamespaceAndPath(BeeConverter.MOD_ID, path);
  }

  public static void convertsBeeIntoOutput(GameTestHelper helper) {
    ConverterBlockEntity converter = place(helper);
    loadHopperConversion(helper, converter, 3);

    int duration = converter.attemptDuration();
    int expectedEnergy =
        ConversionProcess.energyPerTick(BeeConverterConfig.ENERGY_PER_ATTEMPT.get(), duration)
            * duration;

    helper.succeedWhen(
        () -> {
          ItemStack output = slot(converter, ConverterItemHandler.SLOT_OUTPUT);
          helper.assertTrue(BeeCage.isFilled(output), "output should hold a filled cage");
          helper.assertTrue(
              "productivebees:collector_bee".equals(BeeCage.getBeeType(output)),
              "output bee should be a collector bee but was " + BeeCage.getBeeType(output));
          helper.assertTrue(
              slot(converter, ConverterItemHandler.SLOT_CAGE).isEmpty(),
              "input cage should be consumed");
          helper.assertTrue(
              slot(converter, ConverterItemHandler.SLOT_ITEM).getCount() == 2,
              "exactly one hopper should be spent");
          int spent = FULL_ENERGY - converter.getEnergy().getAmountAsInt();
          helper.assertTrue(
              spent == expectedEnergy,
              "energy spent should be " + expectedEnergy + " but was " + spent);
        });
  }

  public static void fourSpeedierUpgradesConvertAlmostInstantly(GameTestHelper helper) {
    ConverterBlockEntity converter = place(helper);
    for (int i = 0; i < ConverterBlockEntity.UPGRADE_SLOTS; i++) {
      converter.getUpgradeHandler().set(i, ItemResource.of(LibItems.UPGRADE_TIME_2.get()), 1);
    }
    helper.assertTrue(converter.speedUnits() == 8, "four Speedier upgrades are eight speed units");
    loadHopperConversion(helper, converter, 1);

    // Without upgrades this takes 400 ticks; the 40 tick timeout fails the test if they are
    // ignored.
    helper.succeedWhen(
        () ->
            helper.assertTrue(
                BeeCage.isFilled(slot(converter, ConverterItemHandler.SLOT_OUTPUT)),
                "the bee should be converted within a few ticks"));
  }

  public static void acceptsOnlySpeedUpgradesOnePerSlot(GameTestHelper helper) {
    ConverterBlockEntity converter = place(helper);
    var upgrades = converter.getUpgradeHandler();

    helper.assertTrue(
        simulateInsert(upgrades, 0, new ItemStack(LibItems.UPGRADE_PRODUCTIVITY.get())) == 0,
        "a productivity upgrade must be rejected");
    helper.assertTrue(
        simulateInsert(upgrades, 0, new ItemStack(LibItems.UPGRADE_TIME.get())) == 1,
        "a Speed upgrade should be accepted");
    helper.assertTrue(
        simulateInsert(upgrades, 0, new ItemStack(LibItems.UPGRADE_TIME_2.get(), 3)) == 1,
        "each slot should hold a single upgrade");
    helper.assertTrue(
        simulateInsert(
                converter.getInventory(),
                ConverterItemHandler.SLOT_ITEM,
                new ItemStack(LibItems.UPGRADE_TIME.get()))
            == 0,
        "an upgrade must not be accepted as the conversion item");
    helper.succeed();
  }

  public static void doesNothingWithoutEnergy(GameTestHelper helper) {
    ConverterBlockEntity converter = place(helper);
    converter.getInventory().setStack(ConverterItemHandler.SLOT_CAGE, beeCage(helper));
    converter
        .getInventory()
        .setStack(ConverterItemHandler.SLOT_ITEM, new ItemStack(Items.HOPPER, 3));

    helper.runAfterDelay(
        converter.attemptDuration() + 20L,
        () -> {
          helper.assertTrue(
              slot(converter, ConverterItemHandler.SLOT_ITEM).getCount() == 3,
              "no item should be spent without energy");
          helper.assertTrue(
              slot(converter, ConverterItemHandler.SLOT_OUTPUT).isEmpty(),
              "nothing should be produced without energy");
          helper.succeed();
        });
  }

  public static void ignoresItemWithoutRecipe(GameTestHelper helper) {
    ConverterBlockEntity converter = place(helper);
    converter.getInventory().setStack(ConverterItemHandler.SLOT_CAGE, beeCage(helper));
    converter.getInventory().setStack(ConverterItemHandler.SLOT_ITEM, new ItemStack(Items.DIRT, 5));
    charge(converter, FULL_ENERGY);

    helper.runAfterDelay(
        converter.attemptDuration() + 20L,
        () -> {
          helper.assertTrue(
              slot(converter, ConverterItemHandler.SLOT_ITEM).getCount() == 5,
              "an item with no recipe must not be spent");
          helper.assertTrue(
              converter.getEnergy().getAmountAsInt() == FULL_ENERGY,
              "no energy should be spent without a matching recipe");
          helper.succeed();
        });
  }

  public static void pausesWhenOutputIsOccupied(GameTestHelper helper) {
    ConverterBlockEntity converter = place(helper);
    converter.getInventory().setStack(ConverterItemHandler.SLOT_OUTPUT, beeCage(helper));
    loadHopperConversion(helper, converter, 3);

    helper.runAfterDelay(
        converter.attemptDuration() + 20L,
        () -> {
          helper.assertTrue(
              slot(converter, ConverterItemHandler.SLOT_ITEM).getCount() == 3,
              "no item should be spent while the output is occupied");
          helper.assertTrue(
              converter.getEnergy().getAmountAsInt() == FULL_ENERGY,
              "no energy should be spent while the output is occupied");
          helper.succeed();
        });
  }

  public static void externalHandlerOnlyExtractsOutput(GameTestHelper helper) {
    ConverterBlockEntity converter = place(helper);
    var external = converter.getExternalInventory();

    helper.assertTrue(
        simulateInsert(external, ConverterItemHandler.SLOT_OUTPUT, beeCage(helper)) == 0,
        "output slot must reject insertion");
    helper.assertTrue(
        simulateInsert(external, ConverterItemHandler.SLOT_CAGE, beeCage(helper)) == 1,
        "a filled cage should be accepted in the cage slot");
    helper.assertTrue(
        simulateInsert(
                external, ConverterItemHandler.SLOT_CAGE, new ItemStack(ModItems.BEE_CAGE.get()))
            == 0,
        "an empty cage must be rejected");
    helper.assertTrue(
        simulateInsert(external, ConverterItemHandler.SLOT_ITEM, beeCage(helper)) == 0,
        "a cage must not be accepted as the conversion item");

    converter.getInventory().setStack(ConverterItemHandler.SLOT_ITEM, new ItemStack(Items.HOPPER));
    helper.assertTrue(
        simulateExtract(external, ConverterItemHandler.SLOT_ITEM) == 0,
        "inputs must not be extractable from outside");

    converter.getInventory().setStack(ConverterItemHandler.SLOT_OUTPUT, beeCage(helper));
    helper.assertTrue(
        simulateExtract(external, ConverterItemHandler.SLOT_OUTPUT) == 1,
        "the output must be extractable");
    helper.succeed();
  }

  public static void survivesSaveAndLoad(GameTestHelper helper) {
    ConverterBlockEntity original = place(helper);
    original.getInventory().setStack(ConverterItemHandler.SLOT_CAGE, beeCage(helper));
    original
        .getInventory()
        .setStack(ConverterItemHandler.SLOT_ITEM, new ItemStack(Items.HOPPER, 7));
    original.getUpgradeHandler().set(2, ItemResource.of(LibItems.UPGRADE_TIME.get()), 1);
    charge(original, 1234);

    var registries = helper.getLevel().registryAccess();
    var saved = original.saveWithFullMetadata(registries);
    var restored =
        (ConverterBlockEntity)
            BlockEntity.loadStatic(
                helper.absolutePos(POS),
                ModBlocks.BEE_CONVERTER.get().defaultBlockState(),
                saved,
                registries);

    helper.assertTrue(restored != null, "block entity should load back");
    helper.assertTrue(
        restored.getEnergy().getAmountAsInt() == 1234, "energy should persist across save/load");
    helper.assertTrue(
        slot(restored, ConverterItemHandler.SLOT_ITEM).getCount() == 7,
        "item count should persist across save/load");
    helper.assertTrue(
        BeeCage.isFilled(slot(restored, ConverterItemHandler.SLOT_CAGE)),
        "cage contents should persist across save/load");
    helper.assertTrue(restored.speedUnits() == 1, "upgrades should persist across save/load");
    helper.succeed();
  }

  public static void speedUpgradeTooltipsListTheConverter(GameTestHelper helper) {
    helper.assertTrue(
        tooltipKeys(LibItems.UPGRADE_TIME.get()).contains(UpgradeTooltips.SPEED_KEY),
        "the Speed upgrade tooltip should list the Bee Converter");
    helper.assertTrue(
        tooltipKeys(LibItems.UPGRADE_TIME_2.get()).contains(UpgradeTooltips.SPEEDIER_KEY),
        "the Speedier upgrade tooltip should list the Bee Converter");
    helper.assertTrue(
        tooltipKeys(LibItems.UPGRADE_PRODUCTIVITY.get()).stream()
            .noneMatch(key -> key.startsWith(BeeConverter.MOD_ID)),
        "upgrades the machine does not accept must not list it");
    helper.succeed();
  }

  /** Posts the event ProductiveLib fires when it builds an upgrade tooltip. */
  private static List<String> tooltipKeys(Item upgrade) {
    var event =
        new UpgradeTooltipEvent(
            new ItemStack(upgrade), Item.TooltipContext.EMPTY, line -> {}, null);
    NeoForge.EVENT_BUS.post(event);
    return event.getValidBlocks().stream()
        .map(UpgradeTooltipEvent.TooltipComponent::translationKey)
        .toList();
  }

  private static ConverterBlockEntity place(GameTestHelper helper) {
    helper.setBlock(POS, ModBlocks.BEE_CONVERTER.get());
    return helper.getBlockEntity(POS, ConverterBlockEntity.class);
  }

  /** Loads a vanilla bee, {@code hoppers} hoppers and a full energy buffer. */
  private static void loadHopperConversion(
      GameTestHelper helper, ConverterBlockEntity converter, int hoppers) {
    converter.getInventory().setStack(ConverterItemHandler.SLOT_CAGE, beeCage(helper));
    converter
        .getInventory()
        .setStack(ConverterItemHandler.SLOT_ITEM, new ItemStack(Items.HOPPER, hoppers));
    charge(converter, FULL_ENERGY);
  }

  private static ItemStack slot(ConverterBlockEntity converter, int slot) {
    return converter.getInventory().getStack(slot);
  }

  /** A bee cage holding a vanilla bee, as produced by Productive Bees when capturing one. */
  private static ItemStack beeCage(GameTestHelper helper) {
    Bee bee = EntityType.BEE.create(helper.getLevel(), EntitySpawnReason.NATURAL);
    ItemStack cage = new ItemStack(ModItems.BEE_CAGE.get());
    BeeCage.captureEntity(bee, cage);
    return cage;
  }

  /** Charges the converter the way a cable would. */
  private static void charge(ConverterBlockEntity converter, int amount) {
    try (var transaction = Transaction.openRoot()) {
      converter.getEnergy().insert(amount, transaction);
      transaction.commit();
    }
  }

  /** How much of {@code stack} the handler would take into {@code slot}; nothing is changed. */
  private static int simulateInsert(
      ResourceHandler<ItemResource> handler, int slot, ItemStack stack) {
    try (var transaction = Transaction.openRoot()) {
      return handler.insert(slot, ItemResource.of(stack), stack.getCount(), transaction);
    }
  }

  /** How many items the handler would give from {@code slot}; nothing is changed. */
  private static int simulateExtract(ResourceHandler<ItemResource> handler, int slot) {
    ItemResource resource = handler.getResource(slot);
    if (resource.isEmpty()) {
      return 0;
    }
    try (var transaction = Transaction.openRoot()) {
      return handler.extract(slot, resource, handler.getAmountAsInt(slot), transaction);
    }
  }
}
