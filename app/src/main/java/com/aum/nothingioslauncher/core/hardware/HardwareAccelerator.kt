package com.aum.nothingioslauncher

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.CombinedVibration
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.MotionEvent
import android.view.View
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import kotlin.math.roundToInt

/**
 * Hardware-Software Acceleration Core for NothingiOSLauncher v6:
 * - 120Hz OLED refresh-rate locking (Nothing Phone 1 & high-Hz Android displays)
 * - Taptic Engine linear-actuator haptic compositions (API 31+ VibrationEffect.Composition)
 * - Interruptible harmonic Spring Physics (androidx.dynamicanimation)
 * - Real GPU Liquid Glass (API 31+ RenderEffect blur & API 33+ AGSL RuntimeShader refraction)
 */
object HardwareAccelerator {

    fun lockMaxRefreshRate(activity: Activity) {
        try {
            val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                activity.display
            } else {
                @Suppress("DEPRECATION")
                activity.windowManager.defaultDisplay
            } ?: return

            val current = display.mode
            val best = display.supportedModes
                .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
                .maxByOrNull { it.refreshRate } ?: return

            if (best.modeId != current.modeId) {
                val lp = activity.window.attributes
                lp.preferredDisplayModeId = best.modeId
                activity.window.attributes = lp
            }
        } catch (_: Exception) {
        }
    }

    object Taptic {

        fun tick(ctx: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val eff = VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.55f)
                    .compose()
                vibrateModern(ctx, eff)
            } else {
                vibrateLegacy(ctx, VibrationEffect.EFFECT_TICK)
            }
        }

        fun click(ctx: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val eff = VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.75f)
                    .compose()
                vibrateModern(ctx, eff)
            } else {
                vibrateLegacy(ctx, VibrationEffect.EFFECT_CLICK)
            }
        }

        fun thud(ctx: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val eff = VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 0.85f)
                    .compose()
                vibrateModern(ctx, eff)
            } else {
                vibrateLegacy(ctx, VibrationEffect.EFFECT_HEAVY_CLICK)
            }
        }

        fun islandMorph(ctx: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val eff = VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.55f)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.85f, 18)
                    .compose()
                vibrateModern(ctx, eff)
            } else {
                vibrateLegacy(ctx, VibrationEffect.EFFECT_CLICK)
            }
        }

        fun success(ctx: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val eff = VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.7f)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f, 65)
                    .compose()
                vibrateModern(ctx, eff)
            } else {
                vibrateLegacy(ctx, VibrationEffect.EFFECT_DOUBLE_CLICK)
            }
        }

        private fun vibrateModern(ctx: Context, effect: VibrationEffect) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val vm = ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                    vm.vibrate(CombinedVibration.createParallel(effect))
                }
            } catch (_: Exception) {
            }
        }

        private fun vibrateLegacy(ctx: Context, predefinedId: Int) {
            try {
                @Suppress("DEPRECATION")
                val v = ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                v.vibrate(VibrationEffect.createPredefined(predefinedId))
            } catch (_: Exception) {
            }
        }
    }

    object SpringPhysics {

        fun springScale(
            view: View,
            target: Float,
            stiffness: Float = 420f,
            damping: Float = 0.68f
        ) {
            SpringAnimation(view, DynamicAnimation.SCALE_X, target).apply {
                spring.stiffness = stiffness
                spring.dampingRatio = damping
                start()
            }
            SpringAnimation(view, DynamicAnimation.SCALE_Y, target).apply {
                spring.stiffness = stiffness
                spring.dampingRatio = damping
                start()
            }
        }

        fun springTranslationY(
            view: View,
            targetY: Float,
            startVelocity: Float = 0f,
            stiffness: Float = 360f,
            damping: Float = 0.78f,
            onEnd: (() -> Unit)? = null
        ) {
            SpringAnimation(view, DynamicAnimation.TRANSLATION_Y, targetY).apply {
                if (startVelocity != 0f) setStartVelocity(startVelocity)
                spring.stiffness = stiffness
                spring.dampingRatio = damping
                if (onEnd != null) {
                    addEndListener { _, _, _, _ -> onEnd() }
                }
                start()
            }
        }

        fun springIslandPulse(view: View) {
            view.scaleX = 0.94f
            view.scaleY = 0.94f
            springScale(view, 1.0f, stiffness = 520f, damping = 0.52f)
        }

        fun attachPressSpring(view: View, pressedScale: Float = 0.90f, hapticOnDown: Boolean = true) {
            view.setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        if (hapticOnDown) Taptic.tick(v.context)
                        springScale(v, pressedScale, stiffness = 650f, damping = 0.85f)
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        springScale(v, 1.0f, stiffness = 380f, damping = 0.58f)
                    }
                }
                false
            }
        }
    }

    object LiquidGlassRenderer {

        private const val AGSL_LIQUID_GLASS = """
            uniform shader content;
            uniform float2 resolution;
            uniform float glassStrength;
            half4 main(float2 coord) {
                float2 uv = coord / max(resolution, float2(1.0, 1.0));
                float edgeX = min(uv.x, 1.0 - uv.x);
                float edgeY = min(uv.y, 1.0 - uv.y);
                float rim = smoothstep(0.18, 0.0, min(edgeX, edgeY));
                float2 refractOffset = (uv - 0.5) * rim * glassStrength * 5.0;
                half4 c = content.eval(coord + refractOffset);
                float topSpecular = smoothstep(0.28, 0.0, uv.y) * 0.14 * glassStrength;
                c.rgb = clamp(c.rgb + half3(topSpecular + rim * 0.08 * glassStrength), 0.0, 1.0);
                return c;
            }
        """

        /**
         * Applies real GPU RenderEffect blur on Android 12+ (API 31+) to a backdrop view.
         */
        fun applyBackdropBlur(view: View, radiusPx: Float) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (radiusPx <= 0.5f) {
                    view.setRenderEffect(null)
                } else {
                    view.setRenderEffect(
                        RenderEffect.createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP)
                    )
                }
            }
        }

        /**
         * Applies real GPU AGSL RuntimeShader Liquid Glass rim refraction on Android 13+ (API 33+)
         * combined with dynamic translucent surface styling across all Android 10+ devices.
         */
        fun applyLiquidGlassSurface(
            view: View,
            opacityPercent: Int,
            cornerRadiusDp: Float = 26f,
            baseColorHex: Int = 0x1C1C1E
        ) {
            val density = view.resources.displayMetrics.density
            val clamped = opacityPercent.coerceIn(10, 95)
            val alphaInt = ((clamped / 100f) * 230f).roundToInt().coerceIn(28, 235)
            val r = (baseColorHex shr 16) and 0xFF
            val g = (baseColorHex shr 8) and 0xFF
            val b = baseColorHex and 0xFF

            val bg = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = cornerRadiusDp * density
                setColor(Color.argb(alphaInt, r, g, b))
                setStroke((1f * density).roundToInt().coerceAtLeast(1), Color.argb((alphaInt / 3).coerceIn(40, 110), 255, 255, 255))
            }
            view.background = bg

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                view.post {
                    try {
                        if (view.width > 0 && view.height > 0) {
                            val shader = RuntimeShader(AGSL_LIQUID_GLASS)
                            shader.setFloatUniform("resolution", view.width.toFloat(), view.height.toFloat())
                            shader.setFloatUniform("glassStrength", (1f - clamped / 130f).coerceIn(0.25f, 1.0f))
                            view.setRenderEffect(RenderEffect.createRuntimeShaderEffect(shader, "content"))
                        }
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }
}
