package dev.jumpserverbridge.datagrip

import com.intellij.DynamicBundle
import org.jetbrains.annotations.Nls
import org.jetbrains.annotations.PropertyKey

internal const val BUNDLE = "messages.JumpServerBundle"

internal object JumpServerBundle {
    private val bundle = DynamicBundle(JumpServerBundle::class.java, BUNDLE)

    fun message(@PropertyKey(resourceBundle = BUNDLE) key: String, vararg args: Any): @Nls String =
        bundle.getMessage(key, *args)
}
