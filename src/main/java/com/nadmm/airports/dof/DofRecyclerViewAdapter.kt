package com.nadmm.airports.dof

import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.nadmm.airports.databinding.DofListItemBinding
import com.nadmm.airports.utils.FormatUtils

/** The nearby obstacles, in the order given: tallest first. */
class DofRecyclerViewAdapter : RecyclerView.Adapter<DofRecyclerViewAdapter.ViewHolder>()
{
    private var obstacles: List<DofListDataModel> = emptyList()

    /**
     * Shows [list] in place of the obstacles shown, keeping the list's scroll
     * position, as it changes every few seconds while the location moves.
     */
    @SuppressLint("NotifyDataSetChanged")
    fun submit(list: List<DofListDataModel>) {
        obstacles = list
        notifyDataSetChanged()
    }

    init {
        setHasStableIds(true)
    }

    inner class ViewHolder(val binding: DofListItemBinding)
        : RecyclerView.ViewHolder(binding.root) {

        fun bind(model: DofListDataModel) {
            with(binding) {
                obstacleType.text = model.obstacleType
                heightMsl.text = FormatUtils.formatFeetMsl(model.mslHeight.toFloat())
                heightAgl.text = FormatUtils.formatFeetAgl(model.aglHeight.toFloat())
                markingType.text = model.markingType
                lightingType.text = model.lightingType
                location.text = model.location
            }
        }
    }

    override fun getItemId(position: Int) = position.toLong()

    override fun getItemCount() = obstacles.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = DofListItemBinding.inflate(
            LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(obstacles[position])
    }
}
