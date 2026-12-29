package com.kinetix.shop.ui.components

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

data class FailureTextSpec(
    val resId: Int,
    val quantity: Int? = null,
    val formatArgs: ImmutableList<Any> = persistentListOf(),
)
