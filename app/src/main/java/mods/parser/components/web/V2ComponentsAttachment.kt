package mods.parser.components.web

import android.graphics.Color
import android.view.View
import android.widget.TextView
import com.bluecord.R
import com.discord.api.botuikit.ActionRowComponent
import com.discord.api.botuikit.ButtonComponent
import com.discord.api.botuikit.Component
import com.discord.api.botuikit.SelectComponent
import com.discord.api.botuikit.UnknownComponent
import com.discord.widgets.chat.list.FragmentLifecycleListener
import com.discord.widgets.chat.list.adapter.WidgetChatListAdapter
import com.discord.widgets.chat.list.adapter.WidgetChatListItem
import com.discord.widgets.chat.list.entries.ChatListEntry
import com.google.android.material.card.MaterialCardView
import mods.activity.browser.DiscordBrowserActivity
import mods.parser.components.V2ChannelSelectComponent
import mods.parser.components.V2Component
import mods.parser.components.V2ContainerComponent
import mods.parser.components.V2FileComponent
import mods.parser.components.V2LabelComponent
import mods.parser.components.V2MediaGalleryComponent
import mods.parser.components.V2MentionableSelectComponent
import mods.parser.components.V2RoleSelectComponent
import mods.parser.components.V2SectionComponent
import mods.parser.components.V2SeparatorComponent
import mods.parser.components.V2TextDisplayComponent
import mods.parser.components.V2ThumbnailComponent
import mods.parser.components.V2UserSelectComponent
import mods.utils.LogUtils
import mods.utils.RefreshUtils.WIDGET_CHAT_LIST

/**
 * Renders readable text content from Discord Components V2 messages natively
 * while keeping the WebView fallback button for interactive V2 controls.
 */
class V2ComponentsAttachment(
    adapter: WidgetChatListAdapter?
) : WidgetChatListItem(R.layout.blue_components_v2_attachment, adapter), FragmentLifecycleListener {

    companion object {
        private val TAG = V2ComponentsAttachment::class.java.simpleName
        private const val FALLBACK_TEXT = "To see interactive V2 components you can open the web app"
        private const val SEPARATOR_LINE = "────────────"

        @JvmStatic
        fun shouldShowCard(component: Component?): Boolean {
            return component is UnknownComponent || component is V2Component
        }
    }

    override fun onPause() {}
    override fun onResume() {}

    override fun onConfigure(i: Int, entry: ChatListEntry?) {
        if (entry !is V2ComponentStubEntry) return

        val titleView = itemView.findViewById<TextView>(R.id.blue_id_1)
        val bodyView = itemView.findViewById<TextView>(R.id.blue_id_2)
        val cardView = itemView.findViewById<MaterialCardView>(R.id.chat_list_item_attachment_card)

        val renderResult = renderComponents(entry.message.components)

        if (titleView != null) {
            titleView.text = if (renderResult.text.isNotEmpty()) "Components V2" else "V2 Component"
        }

        if (bodyView != null) {
            bodyView.text = if (renderResult.text.isNotEmpty()) renderResult.text else FALLBACK_TEXT
            bodyView.setTextIsSelectable(true)
        }

        if (cardView != null) {
            val accent = renderResult.accentColor
            if (accent != null) {
                cardView.strokeWidth = 4
                cardView.strokeColor = Color.rgb((accent shr 16) and 0xFF, (accent shr 8) and 0xFF, accent and 0xFF)
            } else {
                cardView.strokeWidth = 0
            }
        }

        itemView.findViewById<View>(R.id.blue_id_3)?.setOnClickListener {
            DiscordBrowserActivity.startForMessage(
                context = WIDGET_CHAT_LIST!!.requireActivity(),
                message = entry.message
            )
        }
    }

    private data class RenderResult(
        val text: String,
        val accentColor: Int?
    )

    private fun renderComponents(components: List<Component>?): RenderResult {
        if (components.isNullOrEmpty()) return RenderResult("", null)
        val lines = ArrayList<String>()
        var accentColor: Int? = null
        try {
            for (component in components) {
                val foundAccent = appendComponent(component, lines)
                if (accentColor == null && foundAccent != null) {
                    accentColor = foundAccent
                }
            }
        } catch (e: Throwable) {
            LogUtils.log(TAG, "renderComponents failed: ${e.message}")
        }
        return RenderResult(
            text = lines.joinToString("\n").trim(),
            accentColor = accentColor
        )
    }

    private fun appendComponent(component: Component?, lines: MutableList<String>): Int? {
        if (component == null) return null
        var accent: Int? = null
        when (component) {
            is V2ContainerComponent -> {
                accent = component.accentColor
                component.components?.forEach { child ->
                    val childAccent = appendComponent(child, lines)
                    if (accent == null && childAccent != null) accent = childAccent
                }
            }
            is V2SectionComponent -> {
                component.components?.forEach { child ->
                    val childAccent = appendComponent(child, lines)
                    if (accent == null && childAccent != null) accent = childAccent
                }
                appendComponent(component.accessory, lines)
            }
            is V2TextDisplayComponent -> {
                val text = component.content?.trim()
                if (!text.isNullOrEmpty()) {
                    lines.add(text)
                }
            }
            is ActionRowComponent -> {
                val rowParts = ArrayList<String>()
                component.a()?.forEach { child ->
                    when (child) {
                        is ButtonComponent -> {
                            val label = child.d()?.trim()
                            val url = child.f()?.trim()
                            when {
                                !label.isNullOrEmpty() -> rowParts.add("[$label]")
                                !url.isNullOrEmpty() -> rowParts.add("[Link]")
                                else -> rowParts.add("[Button]")
                            }
                        }
                        is SelectComponent -> {
                            val placeholder = child.f()?.trim()
                            rowParts.add(if (!placeholder.isNullOrEmpty()) "[▾ $placeholder]" else "[▾ Select]")
                        }
                        is V2UserSelectComponent -> rowParts.add("[▾ Select user]")
                        is V2RoleSelectComponent -> rowParts.add("[▾ Select role]")
                        is V2MentionableSelectComponent -> rowParts.add("[▾ Select user/role]")
                        is V2ChannelSelectComponent -> rowParts.add("[▾ Select channel]")
                        else -> appendComponent(child, lines)
                    }
                }
                if (rowParts.isNotEmpty()) {
                    lines.add(rowParts.joinToString(" "))
                }
            }
            is ButtonComponent -> {
                val label = component.d()?.trim()
                if (!label.isNullOrEmpty()) {
                    lines.add("[$label]")
                }
            }
            is SelectComponent -> {
                val placeholder = component.f()?.trim()
                lines.add(if (!placeholder.isNullOrEmpty()) "[▾ $placeholder]" else "[▾ Select]")
            }
            is V2FileComponent -> {
                val name = component.name?.trim()
                if (!name.isNullOrEmpty()) {
                    lines.add("📎 $name")
                }
            }
            is V2MediaGalleryComponent -> {
                val items = component.items
                if (!items.isNullOrEmpty()) {
                    val descs = items.mapNotNull { it?.description?.trim() }.filter { it.isNotEmpty() }
                    if (descs.isNotEmpty()) {
                        descs.forEach { lines.add("🖼 $it") }
                    } else {
                        lines.add("🖼 ${items.size} media item(s)")
                    }
                }
            }
            is V2ThumbnailComponent -> {
                val desc = component.description?.trim()
                if (!desc.isNullOrEmpty()) {
                    lines.add("🖼 $desc")
                }
            }
            is V2SeparatorComponent -> {
                lines.add(SEPARATOR_LINE)
            }
            is V2LabelComponent -> {
                val label = component.label?.trim()
                if (!label.isNullOrEmpty()) lines.add(label)
                val desc = component.description?.trim()
                if (!desc.isNullOrEmpty()) lines.add(desc)
                appendComponent(component.component, lines)
            }
        }
        return accent
    }
}
