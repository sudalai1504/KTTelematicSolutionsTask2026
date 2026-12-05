package com.example.kttask.Adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.kttask.Modelclass.LocationModel
import com.example.kttask.R

class LocationAdapter(
    private val locationList: MutableList<LocationModel>,
    private val onItemClick: (LocationModel) -> Unit,
    private val onDeleteClick: (LocationModel) -> Unit
) : RecyclerView.Adapter<LocationAdapter.LocationViewHolder>() {

    class LocationViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvTime: TextView = view.findViewById(R.id.tvTime)
        val tvAddress: TextView = view.findViewById(R.id.tvAddress)
        val btnDelete: ImageView = view.findViewById(R.id.btnDelete)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): LocationViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_location, parent, false)
        return LocationViewHolder(view)
    }

    override fun onBindViewHolder(holder: LocationViewHolder, position: Int) {
        val location = locationList[position]

        holder.tvTime.text = location.time
        holder.tvAddress.text = location.address

        holder.btnDelete.setOnClickListener {
            onDeleteClick(location)
        }

        holder.itemView.setOnClickListener {
            onItemClick(location)
        }
    }

    override fun getItemCount(): Int = locationList.size

    fun addLocation(location: LocationModel) {
        locationList.add(0, location)
        notifyItemInserted(0)
    }

    fun updateLocations(newList: List<LocationModel>) {
        locationList.clear()
        locationList.addAll(newList)
        notifyDataSetChanged()
    }
}
