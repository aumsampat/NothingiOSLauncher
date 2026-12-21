package com.aum.nothingioslauncher

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PageAdapter(
    private val pages: List<List<AppInfo>>,
    private val libraryFolders: List<AppCategoryFolder>,
    private val isJiggleMode: Boolean,
    private val batteryPct: Int,
    private val freeStorageGb: String,
    private val onAppClick: (AppInfo) -> Unit,
    private val onAppLongClick: (AppInfo, View) -> Unit,
    private val onUninstallClick: (AppInfo) -> Unit,
    private val onFolderClick: (AppCategoryFolder) -> Unit,
    private val onOpenCalendar: () -> Unit,
    private val onOpenSpotlight: () -> Unit,
    private val onMediaKey: (Int) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    companion object {
        private const val TYPE_HOME_PAGE = 0
        private const val TYPE_APP_LIBRARY = 1
    }

    class HomePageViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val widgetsRow: View = view.findViewById(R.id.iosWidgetsRow)
        val calendarCard: View = view.findViewById(R.id.calendarWidgetCard)
        val dayName: TextView = view.findViewById(R.id.widgetDayName)
        val dayNum: TextView = view.findViewById(R.id.widgetDayNum)
        val monthYear: TextView = view.findViewById(R.id.widgetMonthYear)
        val batteryText: TextView = view.findViewById(R.id.widgetBatteryText)
        val storageText: TextView = view.findViewById(R.id.widgetStorageText)
        val mediaPrev: View = view.findViewById(R.id.widgetMediaPrev)
        val mediaPlay: View = view.findViewById(R.id.widgetMediaPlay)
        val mediaNext: View = view.findViewById(R.id.widgetMediaNext)
        val recyclerView: RecyclerView = view.findViewById(R.id.pageRecyclerView)
    }

    class LibraryPageViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val titleBtn: TextView = view.findViewById(R.id.appLibraryTitle)
        val recyclerView: RecyclerView = view.findViewById(R.id.appLibraryRecycler)
    }

    override fun getItemViewType(position: Int): Int {
        return if (position == pages.size) TYPE_APP_LIBRARY else TYPE_HOME_PAGE
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == TYPE_APP_LIBRARY) {
            LibraryPageViewHolder(inflater.inflate(R.layout.item_app_library_page, parent, false))
        } else {
            HomePageViewHolder(inflater.inflate(R.layout.item_home_page, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        if (holder is LibraryPageViewHolder) {
            holder.titleBtn.setOnClickListener { onOpenSpotlight() }
            holder.recyclerView.layoutManager = GridLayoutManager(holder.itemView.context, 2)
            holder.recyclerView.adapter = AppLibraryAdapter(libraryFolders, onFolderClick)
            return
        }

        val h = holder as HomePageViewHolder
        if (position == 0) {
            h.widgetsRow.visibility = View.VISIBLE
            val now = Date()
            h.dayName.text = SimpleDateFormat("EEEE", Locale.getDefault()).format(now).uppercase()
            h.dayNum.text = SimpleDateFormat("d", Locale.getDefault()).format(now)
            h.monthYear.text = SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(now)
            h.batteryText.text = "$batteryPct%"
            h.storageText.text = "$freeStorageGb free"

            h.calendarCard.setOnClickListener { onOpenCalendar() }
            h.mediaPrev.setOnClickListener { onMediaKey(android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS) }
            h.mediaPlay.setOnClickListener { onMediaKey(android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }
            h.mediaNext.setOnClickListener { onMediaKey(android.view.KeyEvent.KEYCODE_MEDIA_NEXT) }
        } else {
            h.widgetsRow.visibility = View.GONE
        }

        h.recyclerView.layoutManager = GridLayoutManager(h.itemView.context, 4)
        h.recyclerView.adapter = AppGridAdapter(
            apps = pages[position],
            isJiggleMode = isJiggleMode,
            onAppClick = onAppClick,
            onAppLongClick = onAppLongClick,
            onUninstallClick = onUninstallClick
        )
    }

    override fun getItemCount(): Int = pages.size + 1
}
