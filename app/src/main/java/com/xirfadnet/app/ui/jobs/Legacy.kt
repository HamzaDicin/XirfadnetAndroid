package com.xirfadnet.app.ui.jobs

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.xirfadnet.app.ui.components.FactList
import com.xirfadnet.app.ui.components.PageHeader

// Only until the last screens that use them have the new design
@Composable
fun PageTitle(title: String, subtitle: String? = null) = PageHeader(title, description = subtitle)

@Composable
internal fun Detail(@Suppress("UNUSED_PARAMETER") icon: ImageVector, label: String, value: String) = FactList(listOf(label to value))
