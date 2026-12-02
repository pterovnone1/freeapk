package com.mclanhub.app

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.mclanhub.app.databinding.ItemWorldBinding

class WorldAdapter(
    private val onClick: (World) -> Unit
) : RecyclerView.Adapter<WorldAdapter.VH>() {

    private var items: List<World> = emptyList()

    class VH(val binding: ItemWorldBinding) : RecyclerView.ViewHolder(binding.root)

    fun submit(list: List<World>) {
        items = list
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val inflater = LayoutInflater.from(parent.context)
        return VH(ItemWorldBinding.inflate(inflater, parent, false))
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val world = items[position]
        holder.binding.name.text = world.name
        holder.binding.address.text = world.endpoint
        holder.binding.root.setOnClickListener { onClick(world) }
    }
}
