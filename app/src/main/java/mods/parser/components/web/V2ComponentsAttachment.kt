package mods.parser.components.web

import android.graphics.Color
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.method.LinkMovementMethod
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.text.style.URLSpan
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
import java.util.regex.Pattern

/**
 * Renders Discord Components V2 messages natively with basic Markdown and
 * custom-emoji cleanup while keeping the WebView fallback button for
 * interactive controls.
 */
class V2ComponentsAttachment(
    adapter: WidgetChatListAdapter?
) : WidgetChatListItem(R.layout.blue_components_v2_attachment, adapter), FragmentLifecycleListener {

    companion object {
        private val TAG = V2ComponentsAttachment::class.java.simpleName
        private const val FALLBACK_TEXT = "To see interactive V2 components you can open the web app"
        private const val SEPARATOR_LINE = "────────────"
        private const val MUTED_COLOR = 0xFF949BA4.toInt()
        private const val CODE_BG_COLOR = 0x66000000
        private const val MALE_COLOR = 0xFF58A6FF.toInt()
        private const val FEMALE_COLOR = 0xFFF47FFF.toInt()

        private val CUSTOM_EMOJI_PATTERN = Pattern.compile("<a?:([a-zA-Z0-9_]+):\\d+>")
        private val LINK_PATTERN = Pattern.compile("\\[([^\\]]+)\\]\\((https?://[^)\\s]+)\\)")
        private val INLINE_TOKEN_PATTERN = Pattern.compile(
            "`([^`\\n]+)`|\\*\\*(.+?)\\*\\*|~~(.+?)~~|\\*([^\\*\\n]+)\\*|_([^_\\n]+)_"
        )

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
        val hasContent = renderResult.text.isNotEmpty()

        if (titleView != null) {
            if (hasContent) {
                titleView.visibility = View.GONE
            } else {
                titleView.visibility = View.VISIBLE
                titleView.text = "V2 Component"
            }
        }

        if (bodyView != null) {
            if (hasContent) {
                bodyView.text = formatDiscordMarkdown(renderResult.text)
                bodyView.movementMethod = LinkMovementMethod.getInstance()
            } else {
                bodyView.text = FALLBACK_TEXT
            }
            bodyView.setLineSpacing(0f, 1.18f)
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

    private fun formatDiscordMarkdown(raw: String): CharSequence {
        val out = SpannableStringBuilder()
        val lines = raw.split('\n')
        for ((index, originalLine) in lines.withIndex()) {
            if (index > 0) out.append('\n')
            val lineStart = out.length
            var line = originalLine
            var headingScale: Float? = null
            var isSubtext = false

            when {
                line.startsWith("### ") -> {
                    line = line.substring(4)
                    headingScale = 1.08f
                }
                line.startsWith("## ") -> {
                    line = line.substring(3)
                    headingScale = 1.18f
                }
                line.startsWith("# ") -> {
                    line = line.substring(2)
                    headingScale = 1.28f
                }
                line.startsWith("-# ") -> {
                    line = line.substring(3)
                    isSubtext = true
                }
            }

            appendFormattedLine(out, line)
            val lineEnd = out.length
            if (lineEnd > lineStart) {
                if (headingScale != null) {
                    out.setSpan(StyleSpan(Typeface.BOLD), lineStart, lineEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    out.setSpan(RelativeSizeSpan(headingScale), lineStart, lineEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                } else if (isSubtext) {
                    out.setSpan(RelativeSizeSpan(0.84f), lineStart, lineEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    out.setSpan(ForegroundColorSpan(MUTED_COLOR), lineStart, lineEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            }
        }
        return out
    }

    private fun appendFormattedLine(out: SpannableStringBuilder, input: String) {
        val withLinks = LINK_PATTERN.matcher(input)
        var last = 0
        while (withLinks.find()) {
            appendInlineStyles(out, input.substring(last, withLinks.start()))
            val label = withLinks.group(1) ?: ""
            val url = withLinks.group(2) ?: ""
            val start = out.length
            appendInlineStyles(out, label)
            if (out.length > start && url.isNotEmpty()) {
                out.setSpan(URLSpan(url), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            last = withLinks.end()
        }
        appendInlineStyles(out, input.substring(last))
    }

    private fun appendInlineStyles(out: SpannableStringBuilder, text: String) {
        if (text.isEmpty()) return
        val matcher = INLINE_TOKEN_PATTERN.matcher(text)
        var last = 0
        while (matcher.find()) {
            appendWithCustomEmojis(out, text.substring(last, matcher.start()))
            val code = matcher.group(1)
            val bold = matcher.group(2)
            val strike = matcher.group(3)
            val italicStar = matcher.group(4)
            val italicUnder = matcher.group(5)
            val start = out.length
            when {
                code != null -> {
                    out.append(code)
                    if (out.length > start) {
                        out.setSpan(TypefaceSpan("monospace"), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        out.setSpan(BackgroundColorSpan(CODE_BG_COLOR), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                }
                bold != null -> {
                    appendInlineStyles(out, bold)
                    if (out.length > start) {
                        out.setSpan(StyleSpan(Typeface.BOLD), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                }
                strike != null -> {
                    appendInlineStyles(out, strike)
                    if (out.length > start) {
                        out.setSpan(StrikethroughSpan(), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                }
                italicStar != null -> {
                    appendInlineStyles(out, italicStar)
                    if (out.length > start) {
                        out.setSpan(StyleSpan(Typeface.ITALIC), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                }
                italicUnder != null -> {
                    appendInlineStyles(out, italicUnder)
                    if (out.length > start) {
                        out.setSpan(StyleSpan(Typeface.ITALIC), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                }
            }
            last = matcher.end()
        }
        appendWithCustomEmojis(out, text.substring(last))
    }

    private fun appendWithCustomEmojis(out: SpannableStringBuilder, text: String) {
        if (text.isEmpty()) return
        val matcher = CUSTOM_EMOJI_PATTERN.matcher(text)
        var last = 0
        while (matcher.find()) {
            out.append(text.substring(last, matcher.start()))
            val name = matcher.group(1) ?: ""
            when (name.lowercase()) {
                "_" -> Unit // Drop blank/spacer custom icons (e.g. Pokétwo sprites)
                "male" -> {
                    val s = out.length
                    out.append(" ♂")
                    out.setSpan(ForegroundColorSpan(MALE_COLOR), s, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                "female" -> {
                    val s = out.length
                    out.append(" ♀")
                    out.setSpan(ForegroundColorSpan(FEMALE_COLOR), s, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                "genderless" -> out.append(" ⚲")
                else -> out.append(":$name:")
            }
            last = matcher.end()
        }
        out.append(text.substring(last))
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
