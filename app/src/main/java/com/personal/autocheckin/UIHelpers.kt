package com.personal.autocheckin

import android.app.AlertDialog
import android.content.Context
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

object UIHelpers {
    /**
     * 显示信息对话框
     */
    fun Context.showInfoDialog(title: String, message: String) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("知道了", null)
            .show()
    }

    /**
     * 创建信息图标 (圆圈 + i 字母)
     */
    fun Context.createInfoIcon(onClickMessage: String, title: String = "说明"): View {
        return ImageView(this).apply {
            setImageResource(R.drawable.ic_info)
            layoutParams = LinearLayout.LayoutParams(
                dpToPx(24),
                dpToPx(24)
            ).apply {
                setMargins(dpToPx(8), 0, 0, 0)
            }
            setOnClickListener {
                showInfoDialog(title, onClickMessage)
            }
            contentDescription = "点击查看说明"
        }
    }

    /**
     * 创建卡片容器
     */
    fun Context.createCard(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 0, 0, dpToPx(16))
            }
            setBackgroundResource(R.drawable.bg_card)
            val padding = dpToPx(16)
            setPadding(padding, padding, padding, padding)
            elevation = dpToPx(2).toFloat()
        }
    }

    /**
     * 创建卡片标题（带图标和InfoIcon）
     */
    fun Context.createCardTitle(
        title: String,
        iconRes: Int? = null,
        infoMessage: String? = null
    ): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 0, 0, dpToPx(12))
            }

            // 图标
            if (iconRes != null) {
                addView(ImageView(context).apply {
                    setImageResource(iconRes)
                    layoutParams = LinearLayout.LayoutParams(
                        dpToPx(28),
                        dpToPx(28)
                    ).apply {
                        setMargins(0, 0, dpToPx(8), 0)
                    }
                })
            }

            // 标题文字
            addView(TextView(context).apply {
                text = title
                textSize = 20f
                setTypeface(null, Typeface.BOLD)
                setTextColor(resources.getColor(R.color.text_primary, theme))
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                )
            })

            // Info图标
            if (infoMessage != null) {
                addView(createInfoIcon(infoMessage))
            }
        }
    }

    /**
     * 创建权限徽章
     */
    fun Context.createPermissionBadge(label: String, granted: Boolean): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 0, 0, dpToPx(8))
            }

            // 状态图标
            addView(TextView(context).apply {
                text = if (granted) "✓" else "○"
                textSize = 18f
                setTextColor(resources.getColor(
                    if (granted) R.color.success else R.color.text_tertiary,
                    theme
                ))
                layoutParams = LinearLayout.LayoutParams(
                    dpToPx(24),
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    setMargins(0, 0, dpToPx(8), 0)
                }
            })

            // 权限名称
            addView(TextView(context).apply {
                text = label
                textSize = 15f
                setTextColor(resources.getColor(R.color.text_primary, theme))
            })
        }
    }

    /**
     * dp 转 px
     */
    private fun Context.dpToPx(dp: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp.toFloat(),
            resources.displayMetrics
        ).toInt()
    }
}
