package io.github.m4rc0sx.beeconverter.block;

import com.mojang.serialization.MapCodec;
import io.github.m4rc0sx.beeconverter.blockentity.ConverterBlockEntity;
import io.github.m4rc0sx.beeconverter.blockentity.MachineBlockEntity;
import io.github.m4rc0sx.beeconverter.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

public class ConverterBlock extends MachineBlock {
  public static final MapCodec<ConverterBlock> CODEC = simpleCodec(ConverterBlock::new);

  public ConverterBlock(Properties properties) {
    super(properties);
  }

  @Override
  protected MapCodec<? extends BaseEntityBlock> codec() {
    return CODEC;
  }

  @Override
  public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
    return new ConverterBlockEntity(pos, state);
  }

  @Override
  protected BlockEntityType<? extends MachineBlockEntity<?>> blockEntityType() {
    return ModBlockEntities.BEE_CONVERTER.get();
  }
}
