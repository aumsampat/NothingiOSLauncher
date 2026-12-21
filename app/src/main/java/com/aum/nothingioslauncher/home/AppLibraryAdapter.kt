package com.aum.nothingioslauncher

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class AppLibraryAdapter(
    private val folders: List<AppCategoryFolder>,
    private val onFolderClick: (AppCategoryFolder) -> Unit
) : RecyclerView.Adapter<AppLibraryAdapter.FolderViewHolder>() {

    class FolderViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val icon1: ImageView = view.findViewById(R.id.libIcon1)
        val icon2: ImageView = view.findViewById(R.id.libIcon2)
        val icon3: ImageView = view.findViewById(R.id.libIcon3)
        val icon4: ImageView = view.findViewById(R.id.libIcon4)
        val name: TextView = view.findViewById(R.id.libFolderName)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): FolderViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_library_folder, parent, false)
        return FolderViewHolder(view)
    }

    override fun onBindViewHolder(holder: FolderViewHolder, position: Int) {
        val folder = folders[position]
        holder.name.text = "${folder.name} (${folder.apps.size})"
        val slots = listOf(holder.icon1, holder.icon2, holder.icon3, holder.icon4)
        for (i in slots.indices) {
            if (i < folder.apps.size) {
                slots[i].visibility = View.VISIBLE
                slots[i].setImageDrawable(folder.apps[i].icon)
            } else {
                slots[i].visibility = View.INVISIBLE
            }
        }
        holder.itemView.setOnClickListener { onFolderClick(folder) }
    }

    override fun getItemCount(): Int = folders.size
}
