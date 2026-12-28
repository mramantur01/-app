package com.example.ui.components

import androidx.compose.runtime.Composable

/** One thing the phone must allow so that orders reach the driver. [fix] opens the place in the phone's settings. */
internal class PhoneCheck(val title: String, val problem: String, val ok: Boolean, val fix: () -> Unit)

/** The phone checks, run again every time the driver comes back from the phone settings. */
@Composable
internal expect fun rememberPhoneChecks(): List<PhoneCheck>
