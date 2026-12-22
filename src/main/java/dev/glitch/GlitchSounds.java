package dev.glitch;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

public final class GlitchSounds {
    private GlitchSounds() {}

    public static final SoundEvent SYSTEM_RECEIVE = register("lore.system_receive");
    public static final SoundEvent SYSTEM_WARNING = register("lore.system_warning");
    public static final SoundEvent SYSTEM_TIME = register("lore.system_time");
    public static final SoundEvent SYSTEM_BREACH = register("lore.system_breach");
    public static final SoundEvent UNKNOWN_ACTIVATE = register("lore.unknown_activate");
    public static final SoundEvent UNKNOWN_MULTIPLE = register("lore.unknown_multiple");
    public static final SoundEvent UNKNOWN_WRONG_TIME = register("lore.unknown_wrong_time");
    public static final SoundEvent UNKNOWN_LOOK = register("lore.unknown_look");
    public static final SoundEvent UNKNOWN_NAME = register("lore.unknown_name");
    public static final SoundEvent UNKNOWN_FINAL = register("lore.unknown_final");

    private static SoundEvent register(String path) {
        Identifier id = Identifier.fromNamespaceAndPath("glitch", path);
        return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
    }

    public static void initialize() {
        // Forces sound-event registration during common mod initialization.
    }
}
