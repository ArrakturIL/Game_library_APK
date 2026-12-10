package app.nastolki.prototype

import android.provider.Settings
import android.view.HapticFeedbackConstants
import org.godotengine.godot.Godot
import org.godotengine.godot.GodotActivity
import org.godotengine.godot.plugin.GodotPlugin
import org.godotengine.godot.plugin.UsedByGodot

class MainActivity : GodotActivity() {
    override fun getCommandLine(): MutableList<String> =
        super.getCommandLine().toMutableList().apply {
            addAll(listOf("--main-pack", "res://case.pck"))
        }

    override fun getHostPlugins(engine: Godot): Set<GodotPlugin> = setOf(Feedback(engine))
}

class Feedback(engine: Godot) : GodotPlugin(engine) {
    override fun getPluginName() = "PrototypeFeedback"

    @UsedByGodot fun latch() {
        val host = activity ?: return
        host.runOnUiThread { host.window.decorView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
    }

    @UsedByGodot fun reducedMotion(): Boolean {
        val host = activity ?: return false
        return Settings.Global.getFloat(host.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}
