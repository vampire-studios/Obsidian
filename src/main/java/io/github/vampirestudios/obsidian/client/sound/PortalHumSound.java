package io.github.vampirestudios.obsidian.client.sound;

import io.github.vampirestudios.obsidian.addon_modules.ContentUtils;
import io.github.vampirestudios.obsidian.api.obsidian.world.Portal;
import io.github.vampirestudios.obsidian.minecraft.obsidian.PortalEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/**
 * The hum of an open portal, following it and stopping when it does.
 *
 * <p>A repeated one-shot would do most of this, but audibly restarts, does not fade as a loop should,
 * and keeps playing for a moment after the portal has gone. A tickable instance is the difference
 * between a portal that hums and a portal that beeps at you.
 */
@Environment(EnvType.CLIENT)
public class PortalHumSound extends AbstractTickableSoundInstance {

	private final PortalEntity portal;

	private PortalHumSound(PortalEntity portal, SoundEvent sound) {
		super(sound, SoundSource.BLOCKS, portal.level().getRandom());
		this.portal = portal;
		this.looping = true;
		this.delay = 0;
		this.volume = 1.0F;
		this.x = portal.getX();
		this.y = portal.getY() + portal.height() / 2.0;
		this.z = portal.getZ();
	}

	/** Starts the hum for a portal that has just finished opening, when its pack asked for one. */
	public static void start(PortalEntity portal) {
		Portal.FreeStanding form = portal.form();
		if (form == null || form.ambientSound == null) return;

		SoundEvent sound = ContentUtils.getSoundEvent(form.ambientSound);
		if (sound == null) return;

		Minecraft.getInstance().getSoundManager().play(new PortalHumSound(portal, sound));
	}

	@Override
	public void tick() {
		if (portal.isRemoved() || portal.phase() != PortalEntity.Phase.OPEN) {
			stop();
			return;
		}
		x = portal.getX();
		y = portal.getY() + portal.height() / 2.0;
		z = portal.getZ();
	}
}
