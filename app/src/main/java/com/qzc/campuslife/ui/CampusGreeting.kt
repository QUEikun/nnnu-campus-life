package com.qzc.campuslife.ui

import java.time.LocalDateTime

/** A seasonal greeting in the existing one-line header, never an extra banner. */
internal fun campusGreeting(now: LocalDateTime): String = when {
    (now.monthValue == 12 && now.dayOfMonth == 31) ||
        (now.monthValue == 1 && now.dayOfMonth <= 3) -> "新年快乐"
    now.hour < 6 -> "夜深了"
    now.hour < 11 -> "早上好"
    now.hour < 14 -> "中午好"
    now.hour < 18 -> "下午好"
    else -> "晚上好"
}
