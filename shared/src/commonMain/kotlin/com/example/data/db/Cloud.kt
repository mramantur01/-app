package com.example.data.db

/** The app's database, accounts and server. Each app sets them when it starts, before any screen. */
object Cloud {
    lateinit var database: () -> Db
    lateinit var accounts: Accounts
    lateinit var server: ServerCalls

    /** The passenger asked for a seat in the trip with this id: the phone may watch for the answer. */
    var onSeatRequest: (tripId: String) -> Unit = {}

    /** The signed-in user's id, or null. */
    val uid: () -> String? = { accounts.uid }
}
