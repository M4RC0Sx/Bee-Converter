package io.github.m4rc0sx.beeconverter.gametest;

import io.github.m4rc0sx.beeconverter.BeeConverter;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Registers every GameTest of the mod.
 *
 * <p>This package is left out of the released jar: only {@link #register} is called from the mod,
 * and only when GameTests are enabled.
 */
public final class ModGameTests {
  private static final Identifier STRUCTURE = id("empty");

  /** A test: name, timeout in ticks and the test itself. */
  public record Test(String name, int timeoutTicks, Consumer<GameTestHelper> function) {}

  private static final List<Test> TESTS =
      Stream.concat(ConverterGameTests.TESTS.stream(), EncagerGameTests.TESTS.stream()).toList();

  private ModGameTests() {}

  /** Registers the test functions and their test instances on the mod bus. */
  public static void register(IEventBus modEventBus) {
    DeferredRegister<Consumer<GameTestHelper>> functions =
        DeferredRegister.create(Registries.TEST_FUNCTION, BeeConverter.MOD_ID);
    for (Test test : TESTS) {
      functions.register(test.name(), test::function);
    }
    functions.register(modEventBus);
    modEventBus.addListener(ModGameTests::registerTests);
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
}
