package com.example.data.db

import androidx.compose.runtime.Composable

/** What the phone gives an app to reach its own memory and other apps. On Android it is the Context. */
expect abstract class PhoneContext

/** The app's store [name]: settings and things remembered between starts. */
expect fun PhoneContext.keyValues(name: String): KeyValues

/** The same inside a screen. */
@Composable
expect fun phoneContext(): PhoneContext
