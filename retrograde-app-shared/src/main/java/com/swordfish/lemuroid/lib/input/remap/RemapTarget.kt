package com.swordfish.lemuroid.lib.input.remap

/**
 * Everything a physical button can be bound to.
 *
 * Three families, deliberately in one enum so a binding is a single value in the JSON and the
 * remap UI can present one flat list:
 *
 * - `RETRO_*` — libretro pad buttons, the ordinary case.
 * - `ANALOG_*` — synthetic stick deflection. These matter because the Pocket Taco has no sticks
 *   at all (see docs/status.md, Gate 6): without them, systems whose controller config keeps the
 *   D-pad and left stick separate — N64, PSP, DS, 3DS — have no analog input whatsoever.
 * - `ACTION_*` — app functions rather than emulated input.
 *
 * Names are the serialized form, so they are API. Renaming one breaks every config file already
 * written into the `Emulation/` tree.
 */
enum class RemapTarget {
    RETRO_A,
    RETRO_B,
    RETRO_X,
    RETRO_Y,
    RETRO_L,
    RETRO_R,
    RETRO_L2,
    RETRO_R2,
    RETRO_L3,
    RETRO_R3,
    RETRO_START,
    RETRO_SELECT,
    RETRO_UP,
    RETRO_DOWN,
    RETRO_LEFT,
    RETRO_RIGHT,

    ANALOG_LEFT_UP,
    ANALOG_LEFT_DOWN,
    ANALOG_LEFT_LEFT,
    ANALOG_LEFT_RIGHT,
    ANALOG_RIGHT_UP,
    ANALOG_RIGHT_DOWN,
    ANALOG_RIGHT_LEFT,
    ANALOG_RIGHT_RIGHT,

    ACTION_OPEN_MENU,
    ACTION_QUICK_SAVE,
    ACTION_QUICK_LOAD,
    ACTION_QUIT,

    /** Explicitly bound to nothing — distinct from "not mentioned", which inherits the default. */
    UNBOUND,
    ;

    val isAnalog: Boolean
        get() = name.startsWith("ANALOG_")

    val isAction: Boolean
        get() = name.startsWith("ACTION_")

    companion object {
        /** Null rather than throwing: a hand-edited config with a typo must not crash a game. */
        fun parse(name: String): RemapTarget? = entries.firstOrNull { it.name == name.trim() }
    }
}
