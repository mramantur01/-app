package com.example.util

/** Which of the two apps this build is: "KG Taxi" for passengers or "KG Driver". */
object AppKind {
    /** Set by the app before anything else runs. */
    var isDriver: Boolean = false
    /** The version people see: "3.76". */
    var version: String = ""

    const val DRIVER_PAGE_URL = "https://mramantur-site.vercel.app/download.html?app=driver"
}
