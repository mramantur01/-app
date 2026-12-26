package com.example.util

import com.example.data.db.PhoneContext

expect fun AppKind.isDriverInstalled(context: PhoneContext): Boolean
/** Opens the driver app, or its download page if it is not installed. */
expect fun AppKind.openDriverApp(context: PhoneContext)
