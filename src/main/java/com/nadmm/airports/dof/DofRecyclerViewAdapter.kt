package com.nadmm.airports.dof

import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.nadmm.airports.databinding.DofListItemBinding
import com.nadmm.airports.utils.FormatUtils

/**
 * The nearby obstacles, in the order given: tallest first. Each is described
 * only as it scrolls into view, as there can be tens of thousands.
 */
class DofRecyclerViewAdapter : RecyclerView.Adapter<DofRecyclerViewAdapter.ViewHolder>()
{
    private var nearby: NearbyObstacles? = null

    /**
     * Shows [nearby]'s obstacles in place of those shown, keeping the list's
     * scroll position, as they change every few seconds while the location moves.
     */
    @SuppressLint("NotifyDataSetChanged")
    fun submit(nearby: NearbyObstacles?) {
        this.nearby = nearby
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

    override fun getItemCount() = nearby?.obstacles?.size ?: 0

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = DofListItemBinding.inflate(
            LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val nearby = nearby ?: return
        holder.bind(nearby.describe(nearby.obstacles[position]))
    }
}
