package io.github.m4rc0sx.beeconverter.blockentity;

import net.minecraft.world.level.storage.ValueInput;
import net.neoforged.neoforge.transfer.energy.SimpleEnergyHandler;

/**
 * Receive-only FE buffer for the outside world; the machine itself spends energy via {@link
 * #tryConsume}.
 */
final class ConverterEnergy extends SimpleEnergyHandler {
  private final Runnable onChanged;

  ConverterEnergy(int capacity, Runnable onChanged) {
    super(capacity, capacity, 0);
    this.onChanged = onChanged;
  }

  boolean tryConsume(int amount) {
    if (energy < amount) {
      return false;
    }
    if (amount > 0) {
      set(energy - amount);
    }
    return true;
  }

  @Override
  public void deserialize(ValueInput input) {
    super.deserialize(input);
    // The capacity comes from the config and may have shrunk since the energy was saved.
    energy = Math.min(energy, capacity);
  }

  @Override
  protected void onEnergyChanged(int previousAmount) {
    onChanged.run();
  }
}
