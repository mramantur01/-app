package com.example.util

import com.example.data.db.PhoneContext

/** There is no driver app for iPhone yet: always its page. */
actual fun AppKind.isDriverInstalled(context: PhoneContext): Boolean = false

actual fun AppKind.openDriverApp(context: PhoneContext) {
    context.openLink(AppKind.DRIVER_PAGE_URL)
}
