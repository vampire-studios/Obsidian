package io.github.vampirestudios.obsidian.network;

import io.github.vampirestudios.obsidian.Const;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** A bounded snapshot of one nearby event. No event definitions or action lists cross the wire. */
public record ObjectiveTrackerPayload(String run, Identifier dimension, Component title,
                                      List<Row> rows) implements CustomPacketPayload {
	public static final Type<ObjectiveTrackerPayload> TYPE = new Type<>(Const.id("objective_tracker"));
	public static final ObjectiveTrackerPayload EMPTY = new ObjectiveTrackerPayload("", Identifier.withDefaultNamespace("overworld"), Component.empty(), List.of());
	public static final StreamCodec<RegistryFriendlyByteBuf, ObjectiveTrackerPayload> CODEC = StreamCodec.of((buffer, payload) -> {
		buffer.writeUtf(payload.run, 128);
		Identifier.STREAM_CODEC.encode(buffer, payload.dimension);
		ComponentSerialization.STREAM_CODEC.encode(buffer, payload.title);
		buffer.writeVarInt(payload.rows.size());
		for (Row row : payload.rows) {
			buffer.writeUtf(row.id, 128);
			ComponentSerialization.STREAM_CODEC.encode(buffer, row.label);
			buffer.writeVarInt(row.progress);
			buffer.writeVarInt(row.target);
			buffer.writeBoolean(row.timed);
			buffer.writeBoolean(row.marker.isPresent());
			row.marker.ifPresent(pos -> BlockPos.STREAM_CODEC.encode(buffer, pos));
		}
	}, buffer -> {
		String run = buffer.readUtf(128);
		Identifier dimension = Identifier.STREAM_CODEC.decode(buffer);
		Component title = ComponentSerialization.STREAM_CODEC.decode(buffer);
		int size = buffer.readVarInt();
		if (size < 0 || size > 32) throw new IllegalArgumentException("Too many objective tracker rows");
		List<Row> rows = new ArrayList<>(size);
		for (int i = 0; i < size; i++) {
			String id = buffer.readUtf(128);
			Component label = ComponentSerialization.STREAM_CODEC.decode(buffer);
			int progress = buffer.readVarInt(), target = buffer.readVarInt();
			if (target < 1 || target > 1200000 || progress < 0 || progress > target)
				throw new IllegalArgumentException("Invalid objective progress");
			rows.add(new Row(id, label, progress, target, buffer.readBoolean(),
					buffer.readBoolean() ? Optional.of(BlockPos.STREAM_CODEC.decode(buffer)) : Optional.empty()));
		}
		return new ObjectiveTrackerPayload(run, dimension, title, List.copyOf(rows));
	});

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public record Row(String id, Component label, int progress, int target, boolean timed, Optional<BlockPos> marker) {
	}
}
