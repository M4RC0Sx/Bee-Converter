package io.github.m4rc0sx.beeconverter.block;

import com.mojang.serialization.MapCodec;
import io.github.m4rc0sx.beeconverter.blockentity.EncagerBlockEntity;
import io.github.m4rc0sx.beeconverter.blockentity.MachineBlockEntity;
import io.github.m4rc0sx.beeconverter.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

public class EncagerBlock extends MachineBlock {
  public static final MapCodec<EncagerBlock> CODEC = simpleCodec(EncagerBlock::new);

  public EncagerBlock(Properties properties) {
    super(properties);
  }

  @Override
  protected MapCodec<? extends BaseEntityBlock> codec() {
    return CODEC;
  }

  @Override
  public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
    return new EncagerBlockEntity(pos, state);
  }

  @Override
  protected BlockEntityType<? extends MachineBlockEntity<?>> blockEntityType() {
    return ModBlockEntities.BEE_ENCAGER.get();
  }
}
