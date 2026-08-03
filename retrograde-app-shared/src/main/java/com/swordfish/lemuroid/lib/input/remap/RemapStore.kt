package com.swordfish.lemuroid.lib.input.remap

import java.io.File

/**
 * Reads and writes per-game remap configs in the `Emulation/configs/` tree.
 *
 * Writes are atomic — temp file then rename — because these files are also a sync target. A
 * half-written config that OneDrive uploaded, or that a crash left truncated, would be a config
 * the resolver silently ignores, and the user would have no way to tell that from "my remap did
 * not save".
 *
 * Takes a plain [File] for the configs root rather than a `DirectoriesManager`, so the whole
 * class runs against a `TemporaryFolder` in unit tests.
 */
class RemapStore(private val configsRoot: File) {
    fun configFile(
        systemId: String,
        gameFileName: String,
    ): File = File(File(configsRoot, systemId), GameRemapConfig.fileNameFor(gameFileName))

    /** Null when there is no config, or when there is one and it is unreadable. */
    fun load(
        systemId: String,
        gameFileName: String,
    ): GameRemapConfig? = (loadDetailed(systemId, gameFileName) as? GameRemapConfig.ParseResult.Success)?.config

    /**
     * As [load], but says *why* nothing came back.
     *
     * Callers that can show the user something should prefer this. A config that is refused looks
     * identical on screen to a config that was never written — which is precisely the invisible
     * state that made a working remap look broken for three rounds at Gate 7.
     *
     * @return null when there is genuinely no file, as opposed to a file that could not be used.
     */
    fun loadDetailed(
        systemId: String,
        gameFileName: String,
    ): GameRemapConfig.ParseResult? {
        val file = configFile(systemId, gameFileName)
        if (!file.isFile) {
            return null
        }
        val text = runCatching { file.readText() }.getOrNull() ?: return GameRemapConfig.ParseResult.Malformed
        return GameRemapConfig.parse(text)
    }

    /**
     * @return whether the write succeeded. Callers surface failure: silently losing a remap the
     *   user just recorded is worse than saying so.
     */
    fun save(
        systemId: String,
        gameFileName: String,
        config: GameRemapConfig,
    ): Boolean {
        val target = configFile(systemId, gameFileName)

        return runCatching {
            target.parentFile?.mkdirs()

            // Same directory as the target, so the rename stays within one filesystem.
            val temp = File(target.parentFile, "${target.name}.tmp")
            temp.writeText(GameRemapConfig.toJson(config))

            // renameTo will not overwrite on some filesystems, so clear the way first. The window
            // between delete and rename is why the temp file is written in full beforehand.
            if (target.exists()) {
                target.delete()
            }

            if (!temp.renameTo(target)) {
                temp.delete()
                error("Could not rename ${temp.name} into place")
            }
            true
        }.getOrDefault(false)
    }

    /**
     * Every game that already has a config, for the "copy from another game" picker.
     *
     * Reads the tree rather than an index: the whole point of the visible `Emulation/` layout is
     * that a file dropped in by hand, or arriving over sync, is as real as one the app wrote.
     */
    fun listConfigured(): List<ConfiguredGame> =
        configsRoot.listFiles()
            .orEmpty()
            .filter { it.isDirectory }
            .flatMap { systemDir ->
                systemDir.listFiles()
                    .orEmpty()
                    .filter { it.isFile && it.name.endsWith(GameRemapConfig.FILE_SUFFIX) }
                    .map {
                        ConfiguredGame(
                            systemId = systemDir.name,
                            gameFileName = it.name.removeSuffix(GameRemapConfig.FILE_SUFFIX),
                        )
                    }
            }
            .sortedWith(compareBy({ it.systemId }, { it.gameFileName }))

    data class ConfiguredGame(
        val systemId: String,
        val gameFileName: String,
    )

    /** Removing a config is how "reset to defaults" is expressed — no config means defaults. */
    fun delete(
        systemId: String,
        gameFileName: String,
    ): Boolean = runCatching { configFile(systemId, gameFileName).delete() }.getOrDefault(false)

    /**
     * Copies another game's config, for the "copy from another game" action. Viewport comes along
     * with it, since a layout that suited one game usually suits the next on the same system.
     */
    fun copy(
        fromSystemId: String,
        fromGameFileName: String,
        toSystemId: String,
        toGameFileName: String,
    ): Boolean {
        val source = load(fromSystemId, fromGameFileName) ?: return false
        return save(toSystemId, toGameFileName, source)
    }
}
