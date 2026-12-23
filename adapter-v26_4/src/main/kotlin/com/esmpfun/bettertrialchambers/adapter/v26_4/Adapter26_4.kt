package com.esmpfun.bettertrialchambers.adapter.v26_4

import com.esmpfun.bettertrialchambers.adapter.v26_3.Adapter26_3
import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.TooltipDisplay
import org.bukkit.inventory.ItemStack

/**
 * 26.4: as 26.3, plus menu items that keep their lore lines. The 26.4 client re-wraps every
 * tooltip line wider than 170 pixels unless the item says not to.
 */
class Adapter26_4 : Adapter26_3() {
    override val versions = "26.4 and 26.4.1"

    override fun menuItem(item: ItemStack): ItemStack {
        if (item.isEmpty) return item
        val current = item.getData(DataComponentTypes.TOOLTIP_DISPLAY)
        if (current != null && !current.splitLines()) return item
        val display = TooltipDisplay.tooltipDisplay().splitLines(false)
        if (current != null) {
            display.hideTooltip(current.hideTooltip()).hiddenComponents(current.hiddenComponents())
        }
        return item.clone().apply { setData(DataComponentTypes.TOOLTIP_DISPLAY, display.build()) }
    }
}
