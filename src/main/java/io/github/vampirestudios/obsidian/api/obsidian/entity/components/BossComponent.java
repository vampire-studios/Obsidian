package io.github.vampirestudios.obsidian.api.obsidian.entity.components;

import io.github.vampirestudios.obsidian.api.obsidian.PackText;
import io.github.vampirestudios.obsidian.api.obsidian.entity.Component;

public class BossComponent extends Component {

	public int hud_range = 55;
	public PackText name;
	public boolean should_darken_sky = false;
	/** {@code pink}, {@code blue}, {@code red}, {@code green}, {@code yellow}, {@code purple} or {@code white}. */
	public String color = "purple";
	/** {@code progress}, or {@code notched_6}, {@code notched_10}, {@code notched_12}, {@code notched_20}. */
	public String style = "progress";

}