package com.aum.nothingioslauncher

import android.animation.ObjectAnimator
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class AppGridAdapter(
    private val apps: List<AppInfo>,
    private val isJiggleMode: Boolean,
    private val onAppClick: (AppInfo) -> Unit,
    private val onAppLongClick: (AppInfo, View) -> Unit,
    private val onUninstallClick: (AppInfo) -> Unit
) : RecyclerView.Adapter<AppGridAdapter.AppViewHolder>() {

    class AppViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val content: View = view.findViewById(R.id.iconContent)
        val icon: ImageView = view.findViewById(R.id.appIcon)
        val label: TextView = view.findViewById(R.id.appLabel)
        val removeBadge: TextView = view.findViewById(R.id.jiggleRemoveBadge)
        var jiggleAnim: ObjectAnimator? = null
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AppViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_app_icon, parent, false)
        return AppViewHolder(view)
    }

    override fun onBindViewHolder(holder: AppViewHolder, position: Int) {
        val app = apps[position]
        holder.icon.setImageDrawable(app.icon)
        IosThemeEngine.applyIconAppearance(holder.itemView.context, holder.icon)
        val largeIcons = IosThemeEngine.isLargeIconsEnabled(holder.itemView.context)
        holder.label.text = app.label
        holder.label.visibility = if (largeIcons) View.GONE else View.VISIBLE

        holder.jiggleAnim?.cancel()
        holder.content.rotation = 0f

        if (isJiggleMode) {
            holder.removeBadge.visibility = View.VISIBLE
            holder.removeBadge.setOnClickListener { onUninstallClick(app) }
            val startAngle = if (position % 2 == 0) -2.2f else 2.2f
            holder.jiggleAnim = ObjectAnimator.ofFloat(holder.content, "rotation", startAngle, -startAngle).apply {
                duration = 135L + (position % 3) * 15L
                repeatCount = ObjectAnimator.INFINITE
                repeatMode = ObjectAnimator.REVERSE
                start()
            }
        } else {
            holder.removeBadge.visibility = View.GONE
        }

        // Real hardware-accelerated iOS SpringBoard harmonic spring physics + Taptic tick
        HardwareAccelerator.SpringPhysics.attachPressSpring(holder.itemView, pressedScale = 0.87f, hapticOnDown = true)

        holder.itemView.setOnClickListener {
            if (!isJiggleMode) onAppClick(app)
        }
        holder.itemView.setOnLongClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            onAppLongClick(app, it)
            true
        }
    }

    override fun onViewRecycled(holder: AppViewHolder) {
        super.onViewRecycled(holder)
        holder.jiggleAnim?.cancel()
        holder.content.rotation = 0f
    }

    override fun getItemCount(): Int = apps.size
}
