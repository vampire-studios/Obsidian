package io.github.vampirestudios.obsidian.minecraft.obsidian;

import io.github.vampirestudios.obsidian.addon_modules.ContentUtils;
import io.github.vampirestudios.obsidian.api.obsidian.world.Portal;
import io.github.vampirestudios.obsidian.registry.ContentRegistries;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * A portal with no frame: one flat surface standing in the world, which carries anything that walks
 * into it exactly as a framed portal does.
 *
 * <p>It needs no ground, no frame and no room, which is what makes it the natural shape for a rift an
 * event tears open. It is saved with its chunk like any other entity, so unlike the block form it needs
 * nothing written to the level to survive a restart.
 *
 * <p>It outlives its own ending: a portal that has finished still has to close, so it goes on existing
 * through the animation and stops carrying travellers the moment it starts to shut.
 */
public class PortalEntity extends Entity {

	/** What the portal is doing. Only an {@link Phase#OPEN} portal carries anyone anywhere. */
	public enum Phase {
		OPENING,
		OPEN,
		/** Finished its job and shutting gracefully. */
		CLOSING,
		/** Collapsing, because it ran out of stability or lost its definition. */
		BREAKING;

		private static final Phase[] VALUES = values();

		static Phase of(byte id) {
			return id >= 0 && id < VALUES.length ? VALUES[id] : OPEN;
		}
	}

	private static final EntityDataAccessor<String> DATA_PORTAL =
			SynchedEntityData.defineId(PortalEntity.class, EntityDataSerializers.STRING);
	private static final EntityDataAccessor<Float> DATA_WIDTH =
			SynchedEntityData.defineId(PortalEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_HEIGHT =
			SynchedEntityData.defineId(PortalEntity.class, EntityDataSerializers.FLOAT);
	/** Sent on change only; each side counts the ticks within a phase itself. */
	private static final EntityDataAccessor<Byte> DATA_PHASE =
			SynchedEntityData.defineId(PortalEntity.class, EntityDataSerializers.BYTE);

	/**
	 * Where the client starts the hum for a portal that has just opened. A hook rather than a direct
	 * call, so this class, which both sides load, names nothing client-only.
	 */
	private static Consumer<PortalEntity> clientOpened = portal -> { };

	/** Ticks spent in the current phase, counted on both sides rather than sent every tick. */
	private int phaseTicks;
	/** Travellers left before it closes; -1 when it closes for some other reason, or not at all. */
	private int remainingUses = -1;
	/** Ticks left before it collapses on its own; -1 when nothing is counting. */
	private int remainingLife = -1;
	private boolean humStarted;

	public PortalEntity(EntityType<?> type, Level level) {
		super(type, level);
		noPhysics = true;
		setNoGravity(true);
	}

	public static void onClientOpened(Consumer<PortalEntity> listener) {
		clientOpened = listener;
	}

	/** Puts a free-standing portal into the world, facing {@code yaw}. */
	public static PortalEntity place(Level level, double x, double y, double z, float yaw, Portal portal) {
		PortalEntity entity = new PortalEntity(io.github.vampirestudios.obsidian.Obsidian.PORTAL, level);
		entity.setPos(x, y, z);
		entity.setYRot(yaw);
		entity.setYHeadRot(yaw);
		entity.apply(portal);
		level.addFreshEntity(entity);
		return entity;
	}

	/** Takes on a definition: its size, its lifetime, and the id the client draws it from. */
	public void apply(Portal portal) {
		Portal.FreeStanding form = portal.freeStanding == null ? new Portal.FreeStanding() : portal.freeStanding;
		entityData.set(DATA_PORTAL, portal.id == null ? "" : portal.id.toString());
		entityData.set(DATA_WIDTH, form.widthValue());
		entityData.set(DATA_HEIGHT, form.heightValue());
		setPhase(form.openTicksValue() > 0 ? Phase.OPENING : Phase.OPEN);
		remainingUses = portal.usesValue() > 0 ? portal.usesValue() : -1;
		remainingLife = lifetimeOf(portal);
		refreshDimensions();
		effects(form.openSound, form.openParticle, 12);
	}

	/**
	 * How long a portal with stability stays open, in ticks. Variants do not apply here — there is no
	 * block to swap — so the whole lifecycle collapses to a countdown and a collapse.
	 */
	private static int lifetimeOf(Portal portal) {
		Portal.Stability stability = portal.stability;
		if (stability == null || stability.maxValue() <= 0 || stability.decayAmount() <= 0) return -1;
		int steps = (stability.initialValue() + stability.decayAmount() - 1) / stability.decayAmount();
		return Math.max(1, steps * stability.intervalTicks());
	}

	public @Nullable Portal portal() {
		Identifier id = Identifier.tryParse(entityData.get(DATA_PORTAL));
		return id == null ? null : ContentRegistries.PORTALS.getValue(id);
	}

	public Portal.@Nullable FreeStanding form() {
		Portal portal = portal();
		return portal == null ? null : portal.freeStanding;
	}

	public float width() {
		return entityData.get(DATA_WIDTH);
	}

	public float height() {
		return entityData.get(DATA_HEIGHT);
	}

	public Phase phase() {
		return Phase.of(entityData.get(DATA_PHASE));
	}

	public int phaseTicks() {
		return phaseTicks;
	}

	/** How far through the current phase it is, 0 to 1. An instant phase is always finished. */
	public float phaseProgress(float partialTick) {
		int duration = durationOf(phase());
		if (duration <= 0) return 1.0F;
		return Math.clamp((phaseTicks + partialTick) / duration, 0.0F, 1.0F);
	}

	private int durationOf(Phase phase) {
		Portal.FreeStanding form = form();
		if (form == null) return 0;
		return switch (phase) {
			case OPENING -> form.openTicksValue();
			case CLOSING -> form.closeTicksValue();
			case BREAKING -> form.breakTicksValue();
			case OPEN -> 0;
		};
	}

	private void setPhase(Phase phase) {
		entityData.set(DATA_PHASE, (byte) phase.ordinal());
		phaseTicks = 0;
	}

	/** Counts one traveller, starting the close when it has carried all it was going to. */
	public void noteUse() {
		if (remainingUses < 0 || phase() != Phase.OPEN) return;
		remainingUses--;
		if (remainingUses <= 0) beginClose();
	}

	/** Shuts gracefully: its job is done. */
	public void beginClose() {
		if (phase() == Phase.CLOSING || phase() == Phase.BREAKING) return;
		Portal.FreeStanding form = form();
		setPhase(Phase.CLOSING);
		if (form != null) effects(form.closeSound, form.closeParticle, 12);
		if (durationOf(Phase.CLOSING) <= 0) discard();
	}

	/** Collapses: it ran out, or lost the definition that described it. */
	public void beginBreak() {
		if (phase() == Phase.BREAKING) return;
		Portal.FreeStanding form = form();
		setPhase(Phase.BREAKING);
		if (form != null) effects(form.breakSound, form.breakParticle, 24);
		if (form == null || durationOf(Phase.BREAKING) <= 0) discard();
	}

	@Override
	public void tick() {
		super.tick();
		phaseTicks++;

		if (level().isClientSide()) {
			// The hum belongs to a portal that is actually standing open.
			if (phase() == Phase.OPEN && !humStarted) {
				humStarted = true;
				clientOpened.accept(this);
			}
			return;
		}

		Portal portal = portal();
		if (portal == null || portal.freeStanding == null) {
			// Its pack is gone, or no longer describes a free-standing form: it cannot go on standing.
			beginBreak();
			if (phase() == Phase.BREAKING && phaseTicks >= durationOf(Phase.BREAKING)) discard();
			return;
		}
		Portal.FreeStanding form = portal.freeStanding;

		switch (phase()) {
			case OPENING -> {
				if (phaseTicks >= form.openTicksValue()) setPhase(Phase.OPEN);
			}
			case OPEN -> {
				if (remainingLife > 0 && --remainingLife == 0) {
					beginBreak();
					return;
				}
				ambience(form);
				for (Entity traveller : level().getEntities(this, getBoundingBox())) {
					PortalLogic.enter(portal, blockPosition(), traveller);
				}
			}
			// A portal that is shutting carries nobody: walking into one that is visibly closing does
			// nothing, which is the whole point of letting it outlive its ending.
			case CLOSING, BREAKING -> {
				if (phaseTicks >= durationOf(phase())) discard();
			}
		}
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		return false;
	}

	/** Particles drifting across the surface while it stands open. */
	private void ambience(Portal.FreeStanding form) {
		if (form.particle == null || !(level() instanceof ServerLevel server)) return;
		if (server.getRandom().nextInt(3) != 0) return;

		if (BuiltInRegistries.PARTICLE_TYPE.getValue(form.particle) instanceof ParticleOptions particle) {
			// Spread over the surface rather than dotted at its centre: the deltas are the half extents.
			server.sendParticles(particle, getX(), getY() + height() / 2.0, getZ(), 2,
					width() / 2.0, height() / 2.0, width() / 2.0, 0.01);
		}
	}

	/** One moment's worth of sound and particles, for a portal opening, closing or collapsing. */
	private void effects(@Nullable Identifier sound, @Nullable Identifier particle, int count) {
		if (!(level() instanceof ServerLevel server)) return;

		if (sound != null) {
			SoundEvent event = ContentUtils.getSoundEvent(sound);
			if (event != null) {
				server.playSound(null, getX(), getY() + height() / 2.0, getZ(), event, SoundSource.BLOCKS, 1.0F, 1.0F);
			}
		}
		if (particle != null
				&& BuiltInRegistries.PARTICLE_TYPE.getValue(particle) instanceof ParticleOptions options) {
			server.sendParticles(options, getX(), getY() + height() / 2.0, getZ(), count,
					width() / 2.0, height() / 2.0, width() / 2.0, 0.05);
		}
	}

	@Override
	public EntityDimensions getDimensions(Pose pose) {
		return EntityDimensions.fixed(Math.max(0.25F, width()), Math.max(0.25F, height()));
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
		if (DATA_WIDTH.equals(key) || DATA_HEIGHT.equals(key)) refreshDimensions();
		// A phase the client has just been told about starts its animation from the beginning.
		if (DATA_PHASE.equals(key)) phaseTicks = 0;
		super.onSyncedDataUpdated(key);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_PORTAL, "");
		builder.define(DATA_WIDTH, 1.0F);
		builder.define(DATA_HEIGHT, 2.0F);
		builder.define(DATA_PHASE, (byte) Phase.OPEN.ordinal());
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		entityData.set(DATA_PORTAL, input.getStringOr("Portal", ""));
		entityData.set(DATA_WIDTH, Math.clamp(input.getFloatOr("Width", 1.0F), 0.25F, 16.0F));
		entityData.set(DATA_HEIGHT, Math.clamp(input.getFloatOr("Height", 2.0F), 0.25F, 16.0F));
		// A portal reloaded mid-animation comes back open: the moment it was caught in has passed.
		entityData.set(DATA_PHASE, (byte) Phase.OPEN.ordinal());
		phaseTicks = 0;
		remainingUses = input.getIntOr("Uses", -1);
		remainingLife = input.getIntOr("Life", -1);
		refreshDimensions();
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		output.putString("Portal", entityData.get(DATA_PORTAL));
		output.putFloat("Width", width());
		output.putFloat("Height", height());
		output.putInt("Uses", remainingUses);
		output.putInt("Life", remainingLife);
	}

	/** A portal is scenery with a job: it cannot be pushed, hit or picked. */
	@Override
	public boolean isPickable() {
		return false;
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	public boolean isInvulnerable() {
		return true;
	}
}