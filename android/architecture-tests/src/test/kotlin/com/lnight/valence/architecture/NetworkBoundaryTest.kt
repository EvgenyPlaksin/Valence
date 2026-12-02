package com.lnight.valence.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.verify.assertTrue
import org.junit.Test

class NetworkBoundaryTest {
    @Test
    fun `features cannot access network or data infrastructure`() {
        Konsist
            .scopeFromProduction()
            .files
            .filter {
                it.packagee
                    ?.name
                    .orEmpty()
                    .startsWith("com.lnight.valence.features.")
            }.assertTrue { file ->
                file.imports.none { import ->
                    import.name.startsWith("com.lnight.valence.core.network.") ||
                        import.name.startsWith("com.lnight.valence.core.data.") ||
                        import.name.startsWith("com.lnight.valence.core.database.") ||
                        import.name.startsWith("com.lnight.valence.core.crypto.")
                }
            }
    }

    @Test
    fun `data does not depend on auth feature and protocol is confined to network`() {
        Konsist
            .scopeFromProduction()
            .files
            .assertTrue { file ->
                val packageName = file.packagee?.name.orEmpty()
                val imports = file.imports.map { it.name }
                (
                    !packageName.startsWith("com.lnight.valence.core.data.") ||
                        imports.none { it.startsWith("com.lnight.valence.features.auth.") }
                ) &&
                    (
                        imports.none { it.startsWith("com.lnight.valence.protocol.") } ||
                            packageName.startsWith("com.lnight.valence.core.network.")
                    )
            }
    }
}
