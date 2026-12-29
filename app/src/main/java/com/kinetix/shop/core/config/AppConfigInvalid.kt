package com.kinetix.shop.core.config

import kotlinx.collections.immutable.ImmutableList

data class AppConfigInvalid(val problems: ImmutableList<String>) : AppConfigCheckResult
