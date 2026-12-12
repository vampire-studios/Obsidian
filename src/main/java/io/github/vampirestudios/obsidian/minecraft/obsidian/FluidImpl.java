package io.github.vampirestudios.obsidian.minecraft.obsidian;

import io.github.vampirestudios.obsidian.utils.Utils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.quiltmc.qsl.fluid.api.QuiltFluidBlock;
import org.quiltmc.qsl.fluid.impl.QuiltFluid;

public class FluidImpl extends QuiltFluid {

	private final io.github.vampirestudios.obsidian.api.obsidian.fluid.Fluid fluid;
	private QuiltFluidBlock fluidBlock;

	protected FluidImpl(io.github.vampirestudios.obsidian.api.obsidian.fluid.Fluid fluid, Properties properties) {
		super(properties);
		this.fluid = fluid;
	}

	public static FluidImpl register(io.github.vampirestudios.obsidian.api.obsidian.fluid.Fluid fluid) {
		Identifier bucketId = Utils.appendToPath(fluid.id, "_bucket");
		ResourceKey<Item> bucketKey = ResourceKey.create(Registries.ITEM, bucketId);

		FluidImpl impl = new FluidImpl(fluid, properties(fluid, bucketKey));
		QuiltFluidBlock block = new QuiltFluidBlock(impl, BlockBehaviour.Properties.ofLegacyCopy(Blocks.WATER)
				.setId(ResourceKey.create(Registries.BLOCK, fluid.id)));
		Item bucket = new BucketItem(impl, new Item.Properties()
				.stacksTo(1)
				.setId(bucketKey));
		impl.fluidBlock = block;

		Registry.register(BuiltInRegistries.FLUID, fluid.id, impl);
		Registry.register(BuiltInRegistries.BLOCK, fluid.id, block);
		Registry.register(BuiltInRegistries.ITEM, bucketId, bucket);

		return impl;
	}

	private static Properties properties(io.github.vampirestudios.obsidian.api.obsidian.fluid.Fluid fluid, ResourceKey<Item> bucketKey) {
		boolean lavaLike = fluid.parent == io.github.vampirestudios.obsidian.api.obsidian.fluid.Fluid.ParentFluid.LAVA;
		Properties properties = Properties.of()
				.bucketItem(bucketKey)
				.soundEvent(lavaLike ? SoundEvents.BUCKET_FILL_LAVA : SoundEvents.BUCKET_FILL)
				.explosionResistance(fluid.blastResistance)
				.drag(lavaLike ? 0.5F : 0.8F)
				.fogType(lavaLike ? FogType.LAVA : FogType.WATER)
				.fallDistanceMultiplier(lavaLike ? 0.5F : 0.0F);
		ParticleOptions drip = particle(fluid.particleType);
		if (drip != null) properties.dripParticle(drip);
		if (fluid.randomTicking) properties.randomTicking();
		if (!lavaLike) properties.useCameraPositionForFogDetection().pathfindable();
		return properties;
	}

	@Nullable
	private static ParticleOptions particle(@Nullable Identifier id) {
		if (id == null) return null;
		ParticleType<?> type = BuiltInRegistries.PARTICLE_TYPE.getValue(id);
		return type instanceof SimpleParticleType simple ? simple : null;
	}

	@Override
	protected BlockState createLegacyBlock(FluidState state) {
		return this.fluidBlock.defaultBlockState().setValue(BlockStateProperties.LEVEL, getLegacyLevel(state));
	}

	public io.github.vampirestudios.obsidian.api.obsidian.fluid.Fluid getFluid() {
		return this.fluid;
	}

	@Override
	public int getColor(FluidState state, Level world, BlockPos pos) {
		return Integer.parseInt(this.fluid.fluidColor);
	}

	@Override
	public int getFogColor(FluidState state, Entity affected) {
		return Integer.parseInt(this.fluid.fluidFogColor);
	}

	@Override
	public boolean canExtinguish(FluidState state, Entity entity) {
		return this.fluid.canExtinguish;
	}

	@Override
	public boolean canIgnite(FluidState state, Entity affected) {
		return this.fluid.canIgnite;
	}

	@Override
	public float getPushStrength(FluidState state, Entity affected) {
		return this.fluid.pushStrengthChangesWhenWarm
				? affected.level().dimensionType().attributes().contains(EnvironmentAttributes.FAST_LAVA) ? this.fluid.pushStrengthUltrawarm : this.fluid.pushStrength
				: this.fluid.pushStrength;
	}

	@Override
	public float getHorizontalViscosity(FluidState state, Entity affected) {
		return this.fluid.horizontalViscosity;
	}

	@Override
	protected int getSlopeFindDistance(LevelReader worldView) {
		return this.fluid.flowSpeedChangesWhenWarm
				? worldView.dimensionType().attributes().contains(EnvironmentAttributes.FAST_LAVA) ? this.fluid.flowSpeedUltrawarm : this.fluid.flowSpeed
				: this.fluid.flowSpeed;
	}

	@Override
	protected boolean canConvertToSource(ServerLevel serverLevel) {
		return this.fluid.canBeInfinite;
	}

	@Override
	protected int getDropOff(LevelReader worldView) {
		return this.fluid.levelDecreasePerBlockChangesWhenWarm
				? worldView.dimensionType().attributes().contains(EnvironmentAttributes.FAST_LAVA) ? this.fluid.levelDecreasePerBlockUltrawarm : this.fluid.levelDecreasePerBlock
				: this.fluid.levelDecreasePerBlock;
	}

	@Override
	public int getTickDelay(LevelReader worldView) {
		return this.fluid.tickRateChangesWhenWarm
				? worldView.dimensionType().attributes().contains(EnvironmentAttributes.FAST_LAVA) ? this.fluid.tickRateUltrawarm : this.fluid.tickRate
				: this.fluid.tickRate;
	}

	@Override
	public float getVerticalViscosity(FluidState state, Entity affected) {
		return this.fluid.verticalViscosity;
	}

	@Override
	public boolean bobberFloats(FluidState state, FishingHook affected) {
		return this.fluid.fishingBobberFloats;
	}

	@Override
	public boolean canFish(FluidState state, FishingHook affected) {
		return this.fluid.canFish;
	}

	@Override
	public float getDefaultDensity(Level world, BlockPos blockpos) {
		return this.fluid.density;
	}

	@Override
	public float getDefaultTemperature(Level world, BlockPos blockpos) {
		return this.fluid.temperature;
	}

	@Override
	public float getFallDamageReduction(Entity entity) {
		if (this.fluid.fallDamageReductionType != null) {
			return switch (this.fluid.fallDamageReductionType) {
				case NONE -> NO_FALL_DAMAGE_REDUCTION;
				case QUARTER -> QUARTER_FALL_DAMAGE_REDUCTION;
				case HALF -> HALF_FALL_DAMAGE_REDUCTION;
				case THREE_QUARTER -> THREE_QUARTER_FALL_DAMAGE_REDUCTION;
				case FULL -> FULL_FALL_DAMAGE_REDUCTION;
			};
		} else {
			return this.fluid.fallDamageReduction;
		}
	}

	@Nullable
	@Override
	public SoundEvent getSplashSound(Entity splashing, Vec3 splashPos, RandomSource random) {
		return BuiltInRegistries.SOUND_EVENT.getValue(this.fluid.splashSound);
	}

	@Nullable
	@Override
	public SoundEvent getHighSpeedSplashSound(Entity splashing, Vec3 splashPos, RandomSource random) {
		return BuiltInRegistries.SOUND_EVENT.getValue(this.fluid.highSpeedSplashSound);
	}

	@Nullable
	@Override
	public ParticleOptions getSplashParticle(Entity splashing, Vec3 splashPos, RandomSource random) {
		return particle(this.fluid.splashParticle);
	}

	@Nullable
	@Override
	public ParticleOptions getBubbleParticle(Entity splashing, Vec3 splashPos, RandomSource random) {
		return particle(this.fluid.bubbleParticle);
	}

	@Override
	public ResourceKey<LootTable> getFishingLootTable() {
		return this.fluid.fishingLootTable;
	}

	@Override
	public boolean allowSprintSwimming(FluidState state, Entity affected) {
		return this.fluid.allowSprintSwimming;
	}

}
