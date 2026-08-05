package com.swordfish.lemuroid.lib.library

import com.swordfish.lemuroid.common.graphics.ColorUtils
import com.swordfish.lemuroid.lib.R

fun GameSystem.metaSystemID() = MetaSystemID.fromSystemID(id)

/** Meta systems represents a collection of systems which appear the same to the user. It's currently
 *  only for Arcade (without separating FBNeo, MAME2000 or MAME2003).
 *
 *  RetroFork adds [bits] and [releaseYear] so the library can order its rows: by generation first,
 *  then chronologically within it. They are properties rather than a reordering of the entries
 *  themselves, because [color] derives a system's colour from its `ordinal` — shuffling the
 *  declarations would repaint every system card.
 *
 *  [bits] is the number the machine was *sold* as, which is not always the width of its CPU. The
 *  TurboGrafx-16 and the Lynx both ran 8-bit processors behind 16-bit graphics hardware and were
 *  marketed on the larger number, and it is the marketing number everyone remembers a console by.
 *  Two entries are not consoles at all: Arcade spans the whole history, so it sits with the oldest
 *  hardware, and DOS is filed with its 16-bit x86 contemporaries.
 */
enum class MetaSystemID(
    val titleResId: Int,
    val imageResId: Int,
    val systemIDs: List<SystemID>,
    val releaseYear: Int,
    val bits: Int,
) {
    NES(
        R.string.game_system_title_nes,
        R.drawable.game_system_nes,
        listOf(SystemID.NES),
        // Famicom, Japan. The years throughout are first release anywhere, not first release in
        // any particular territory — the NES reached America two years after this.
        releaseYear = 1983,
        bits = 8,
    ),
    SNES(
        R.string.game_system_title_snes,
        R.drawable.game_system_snes,
        listOf(SystemID.SNES),
        releaseYear = 1990,
        bits = 16,
    ),
    GENESIS(
        R.string.game_system_title_genesis,
        R.drawable.game_system_genesis,
        listOf(SystemID.GENESIS, SystemID.SEGACD),
        releaseYear = 1988,
        bits = 16,
    ),
    GB(
        R.string.game_system_title_gb,
        R.drawable.game_system_gb,
        listOf(SystemID.GB),
        releaseYear = 1989,
        bits = 8,
    ),
    GBC(
        R.string.game_system_title_gbc,
        R.drawable.game_system_gbc,
        listOf(SystemID.GBC),
        // 1998 on its own box, but dated with the line it belongs to. The Color is a colour
        // revision of the 1989 Game Boy — same architecture, same carts, plays the whole back
        // catalogue — so listing it after the Nintendo 64 put a fourth-generation handheld two
        // rows below a console that outlived it. The Advance keeps its own 2001, being a new
        // 32-bit design rather than a revision of this one.
        releaseYear = 1989,
        bits = 8,
    ),
    GBA(
        R.string.game_system_title_gba,
        R.drawable.game_system_gba,
        listOf(SystemID.GBA),
        releaseYear = 2001,
        bits = 32,
    ),
    N64(
        R.string.game_system_title_n64,
        R.drawable.game_system_n64,
        listOf(SystemID.N64),
        releaseYear = 1996,
        bits = 64,
    ),
    SMS(
        R.string.game_system_title_sms,
        R.drawable.game_system_sms,
        listOf(SystemID.SMS),
        releaseYear = 1985,
        bits = 8,
    ),
    PSP(
        R.string.game_system_title_psp,
        R.drawable.game_system_psp,
        listOf(SystemID.PSP),
        releaseYear = 2004,
        bits = 32,
    ),
    NDS(
        R.string.game_system_title_nds,
        R.drawable.game_system_ds,
        listOf(SystemID.NDS),
        releaseYear = 2004,
        bits = 32,
    ),
    GG(
        R.string.game_system_title_gg,
        R.drawable.game_system_gg,
        listOf(SystemID.GG),
        releaseYear = 1990,
        bits = 8,
    ),
    ATARI2600(
        R.string.game_system_title_atari2600,
        R.drawable.game_system_atari2600,
        listOf(SystemID.ATARI2600),
        releaseYear = 1977,
        bits = 8,
    ),
    PSX(
        R.string.game_system_title_psx,
        R.drawable.game_system_psx,
        listOf(SystemID.PSX),
        releaseYear = 1994,
        bits = 32,
    ),
    ARCADE(
        R.string.game_system_title_arcade,
        R.drawable.game_system_arcade,
        listOf(SystemID.FBNEO, SystemID.MAME2003PLUS),
        // Not a console, so there is no launch date to quote. Dated to the start of the commercial
        // arcade era, which puts it first — where a category spanning the whole history belongs.
        releaseYear = 1972,
        bits = 8,
    ),
    ATARI7800(
        R.string.game_system_title_atari7800,
        R.drawable.game_system_atari7800,
        listOf(SystemID.ATARI7800),
        // Built in 1984 but shelved in the crash; it did not actually go on sale until 1986.
        releaseYear = 1986,
        bits = 8,
    ),
    LYNX(
        R.string.game_system_title_lynx,
        R.drawable.game_system_lynx,
        listOf(SystemID.LYNX),
        releaseYear = 1989,
        bits = 16,
    ),
    PC_ENGINE(
        R.string.game_system_title_pce,
        R.drawable.game_system_pce,
        listOf(SystemID.PC_ENGINE),
        releaseYear = 1987,
        bits = 16,
    ),
    NGP(
        R.string.game_system_title_ngp,
        R.drawable.game_system_ngp,
        listOf(SystemID.NGP, SystemID.NGC),
        releaseYear = 1998,
        bits = 16,
    ),
    WS(
        R.string.game_system_title_ws,
        R.drawable.game_system_ws,
        listOf(SystemID.WS, SystemID.WSC),
        releaseYear = 1999,
        bits = 16,
    ),
    DOS(
        R.string.game_system_title_dos,
        R.drawable.game_system_dos,
        listOf(SystemID.DOS),
        // MS-DOS 1.0, shipped with the original IBM PC.
        releaseYear = 1981,
        bits = 16,
    ),
    NINTENDO_3DS(
        R.string.game_system_title_3ds,
        R.drawable.game_system_3ds,
        listOf(SystemID.NINTENDO_3DS),
        releaseYear = 2011,
        bits = 32,
    ),
    ;

    fun color(): Int {
        return ColorUtils.color(ordinal.toFloat() / values().size)
    }

    companion object {
        fun fromSystemID(systemID: SystemID): MetaSystemID {
            return when (systemID) {
                SystemID.FBNEO -> ARCADE
                SystemID.MAME2003PLUS -> ARCADE
                SystemID.ATARI2600 -> ATARI2600
                SystemID.GB -> GB
                SystemID.GBC -> GBC
                SystemID.GBA -> GBA
                SystemID.GENESIS -> GENESIS
                SystemID.SEGACD -> GENESIS
                SystemID.GG -> GG
                SystemID.N64 -> N64
                SystemID.NDS -> NDS
                SystemID.NES -> NES
                SystemID.PSP -> PSP
                SystemID.PSX -> PSX
                SystemID.SMS -> SMS
                SystemID.SNES -> SNES
                SystemID.PC_ENGINE -> PC_ENGINE
                SystemID.LYNX -> LYNX
                SystemID.ATARI7800 -> ATARI7800
                SystemID.DOS -> DOS
                SystemID.NGP -> NGP
                SystemID.NGC -> NGP
                SystemID.WS -> WS
                SystemID.WSC -> WS
                SystemID.NINTENDO_3DS -> NINTENDO_3DS
            }
        }
    }
}
