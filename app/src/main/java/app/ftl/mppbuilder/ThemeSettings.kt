package app.ftl.mppbuilder

import org.json.JSONObject

enum class ThemeMode { Auto, Light, Dark }
enum class ColorStyle { Vivid, Standard, Soft, Mono }
enum class BarStyle { Floating, Docked }
enum class TabAnim { Slide, Fade }
enum class GlassLevel { None, Standard, Ultra }

const val SEED_SYSTEM = 0
val DEFAULT_SEED: Int = 0xFF007AFF.toInt()

val TEXT_SCALE_RANGE = 0.8f..1.4f
val UI_SCALE_RANGE = 0.8f..1.3f

data class ThemeSettings(
    val mode: ThemeMode = ThemeMode.Light,
    val pureBlack: Boolean = false,
    val seed: Int = DEFAULT_SEED,
    val style: ColorStyle = ColorStyle.Vivid,
    val bar: BarStyle = BarStyle.Floating,
    val tabAnim: TabAnim = TabAnim.Slide,
    val glass: GlassLevel = GlassLevel.None,
    val customText: Boolean = false,
    val textScale: Float = 1f,
    val customUi: Boolean = false,
    val uiScale: Float = 1f
) {
    fun toJson(): String = JSONObject()
        .put("mode", mode.name)
        .put("pureBlack", pureBlack)
        .put("seed", seed)
        .put("style", style.name)
        .put("bar", bar.name)
        .put("tabAnim", tabAnim.name)
        .put("glass", glass.name)
        .put("customText", customText)
        .put("textScale", textScale.toDouble())
        .put("customUi", customUi)
        .put("uiScale", uiScale.toDouble())
        .toString()

    companion object {
        private inline fun <reified E : Enum<E>> JSONObject.enumOr(key: String, def: E): E =
            runCatching { enumValueOf<E>(optString(key, def.name)) }.getOrDefault(def)

        fun parse(raw: String): ThemeSettings = runCatching {
            val o = JSONObject(raw)
            ThemeSettings(
                mode = o.enumOr("mode", ThemeMode.Light),
                pureBlack = o.optBoolean("pureBlack", false),
                seed = o.optInt("seed", DEFAULT_SEED),
                style = o.enumOr("style", ColorStyle.Vivid),
                bar = o.enumOr("bar", BarStyle.Floating),
                tabAnim = o.enumOr("tabAnim", TabAnim.Slide),
                glass = o.enumOr("glass", GlassLevel.None),
                customText = o.optBoolean("customText", false),
                textScale = o.optDouble("textScale", 1.0).toFloat()
                    .coerceIn(TEXT_SCALE_RANGE.start, TEXT_SCALE_RANGE.endInclusive),
                customUi = o.optBoolean("customUi", false),
                uiScale = o.optDouble("uiScale", 1.0).toFloat()
                    .coerceIn(UI_SCALE_RANGE.start, UI_SCALE_RANGE.endInclusive)
            )
        }.getOrDefault(ThemeSettings())
    }
}
