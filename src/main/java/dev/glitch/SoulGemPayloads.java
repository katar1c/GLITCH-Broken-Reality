package dev.glitch;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public final class SoulGemPayloads {
    private SoulGemPayloads() {}
    public record Use() implements CustomPacketPayload {
        public static final Type<Use> TYPE = new Type<>(Identifier.fromNamespaceAndPath("glitch", "use_soul_gem"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Use> CODEC = StreamCodec.unit(new Use());
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
    public record BlackSky(int seconds) implements CustomPacketPayload {
        public static final Type<BlackSky> TYPE = new Type<>(Identifier.fromNamespaceAndPath("glitch", "black_sky"));
        public static final StreamCodec<RegistryFriendlyByteBuf, BlackSky> CODEC =
            StreamCodec.composite(ByteBufCodecs.INT, BlackSky::seconds, BlackSky::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
    public record Power(String id) implements CustomPacketPayload {
        public static final Type<Power> TYPE = new Type<>(Identifier.fromNamespaceAndPath("glitch", "soul_power"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Power> CODEC =
            StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Power::id, Power::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
}
