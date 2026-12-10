package app.simplecloud.plugin.signs.shared

import app.simplecloud.plugin.signs.shared.config.layout.LayoutConfig

data class SignInput(
    val lines: List<String>,
    val values: Map<String, Any?>,
    val properties: Map<String, Any?>,
    val layout: LayoutConfig,
)
