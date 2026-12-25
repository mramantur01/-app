package com.example.data.firebase

import android.content.Context
import com.example.data.db.AndroidAccounts
import com.example.data.db.AndroidDb
import com.example.data.db.AndroidServerCalls
import com.example.data.db.keyValues

// The shared repositories, made the way the Android code always made them: from a Context.

fun DriverQueueRepository(context: Context): DriverQueueRepository = DriverQueueRepository(AndroidDb.of(context), AndroidDb.uid)

fun DriverLocationRepository(context: Context): DriverLocationRepository = DriverLocationRepository(AndroidDb.of(context), AndroidDb.uid)

fun HelpCallRepository(context: Context): HelpCallRepository = HelpCallRepository(AndroidDb.of(context), AndroidDb.uid)

fun RideShareRepository(context: Context): RideShareRepository = RideShareRepository(AndroidDb.of(context), AndroidDb.uid)

fun ShopRepository(context: Context): ShopRepository = ShopRepository(AndroidDb.of(context))

fun TaxiParkRepository(context: Context): TaxiParkRepository = TaxiParkRepository(AndroidDb.of(context))

fun PhoneCodeRepository(context: Context): PhoneCodeRepository =
    PhoneCodeRepository(AndroidDb.of(context), AndroidAccounts, AndroidServerCalls, context.keyValues("phone_confirmed"))
