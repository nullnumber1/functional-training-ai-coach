package com.nullnumber1.aifit.features.onboarding.vm

import android.content.Context
import com.nullnumber1.aifit.features.onboarding.R

/** Prefills the seed field on the first launch (F1) from the module's own resource. */
fun defaultSeed(context: Context): String = context.getString(R.string.onboarding_seed_default)
